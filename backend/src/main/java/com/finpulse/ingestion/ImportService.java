package com.finpulse.ingestion;

import com.finpulse.account.Account;
import com.finpulse.account.AccountService;
import com.finpulse.account.AccountType;
import com.finpulse.categorization.CategorizationService;
import com.finpulse.categorization.Categorizer;
import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.text.TextNormalizer;
import com.finpulse.transaction.CategorySource;
import com.finpulse.transaction.Transaction;
import com.finpulse.transaction.TransactionRepository;
import com.finpulse.transaction.TransactionSource;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import com.finpulse.shared.event.FinancialDataChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ImportService {

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);
    private static final int IN_CLAUSE_CHUNK = 1000;
    private static final ZoneId BR = ZoneId.of("America/Sao_Paulo");

    public record ImportResult(UUID batchId, ImportFormat format, int imported, int duplicates, int uncategorized,
            boolean balanceUpdated) {
    }

    private record Pending(ParsedStatement.Line line, String normalized, Categorizer.Result category, String key) {
    }

    private final AccountService accountService;
    private final TransactionRepository transactions;
    private final ImportBatchRepository batches;
    private final CategorizationService categorization;
    private final CsvStatementParser csvParser;
    private final OfxStatementParser ofxParser;
    private final ApplicationEventPublisher events;

    public ImportService(AccountService accountService, TransactionRepository transactions,
            ImportBatchRepository batches, CategorizationService categorization,
            ApplicationEventPublisher events, @Value("${finpulse.import.max-rows}") int maxRows) {
        this.events = events;
        this.accountService = accountService;
        this.transactions = transactions;
        this.batches = batches;
        this.categorization = categorization;
        this.csvParser = new CsvStatementParser(maxRows);
        this.ofxParser = new OfxStatementParser(maxRows);
    }

    /**
     * Importa um extrato para uma conta do usuário. Idempotente: reimportar o mesmo arquivo não duplica nada.
     *
     * @param format            formato explícito, ou {@code null} para detectar pelo conteúdo
     * @param positiveIsExpense só CSV: inverte o sinal (faturas de cartão). {@code null} → padrão do tipo de conta
     */
    @Transactional
    public ImportResult importStatement(UUID userId, UUID accountId, byte[] content, ImportFormat format,
            Boolean positiveIsExpense) {
        if (content == null || content.length == 0) {
            throw new BusinessRuleException("O arquivo está vazio.");
        }
        // Lock: a decisão de sobrescrever pelo LEDGERBAL usa balanceUpdatedAt, que não pode mudar no meio
        // (confirmação de saldo ou lançamento manual concorrentes).
        Account account = accountService.lockOwned(userId, accountId);
        String text = TextDecoder.decode(content);
        ImportFormat effectiveFormat = format != null ? format : detect(text);
        boolean invert = positiveIsExpense != null ? positiveIsExpense : account.getType() == AccountType.CREDIT_CARD;

        ParsedStatement statement = switch (effectiveFormat) {
            case CSV -> csvParser.parse(text, invert);
            case OFX -> ofxParser.parse(text);
        };
        List<ParsedStatement.Line> lines = statement.transactions();
        List<String> keys = DedupKeys.generate(lines);
        Set<String> existing = findExisting(accountId, keys);

        List<Categorizer.Rule> userRules = categorization.userRules(userId);
        Set<String> seenInFile = new HashSet<>();
        List<Pending> pending = new ArrayList<>();
        int duplicates = 0;
        int uncategorized = 0;
        for (int i = 0; i < lines.size(); i++) {
            String key = keys.get(i);
            if (existing.contains(key) || !seenInFile.add(key)) {
                duplicates++;
                continue;
            }
            ParsedStatement.Line line = lines.get(i);
            String normalized = TextNormalizer.normalize(line.description());
            Categorizer.Result category = categorization.categorize(normalized, line.amount(), userRules);
            if (category.source() == CategorySource.NONE) {
                uncategorized++;
            }
            pending.add(new Pending(line, normalized, category, key));
        }

        ImportBatch batch = batches.save(
                new ImportBatch(userId, accountId, effectiveFormat, pending.size(), duplicates));
        TransactionSource source = TransactionSource.valueOf(effectiveFormat.name());
        transactions.saveAll(pending.stream().map(p -> new Transaction(userId, accountId, batch.getId(),
                p.line().date(), p.line().amount(), p.line().description(), p.normalized(), p.category().category(),
                p.category().source(), source, p.line().externalId(), p.key())).toList());

        boolean balanceUpdated = maybeUpdateBalance(account, statement);
        if (!pending.isEmpty() || balanceUpdated) {
            events.publishEvent(new FinancialDataChanged(userId));
        }
        // Log sem dados pessoais: só identificadores e contagens (PRD §7).
        log.info("import batch={} format={} imported={} duplicates={} uncategorized={}",
                batch.getId(), effectiveFormat, pending.size(), duplicates, uncategorized);
        return new ImportResult(batch.getId(), effectiveFormat, pending.size(), duplicates, uncategorized,
                balanceUpdated);
    }

    /** Atualiza o saldo da conta corrente/reserva com o LEDGERBAL do OFX, se não for mais antigo que o atual. */
    private static boolean maybeUpdateBalance(Account account, ParsedStatement statement) {
        if (statement.ledgerBalance() == null || statement.balanceAsOf() == null) {
            return false;
        }
        if (account.getType() != AccountType.CHECKING && account.getType() != AccountType.RESERVE) {
            return false;
        }
        LocalDate currentAsOf = account.getBalanceUpdatedAt().atZone(BR).toLocalDate();
        if (statement.balanceAsOf().isBefore(currentAsOf)) {
            return false;
        }
        account.updateBalance(statement.ledgerBalance());
        return true;
    }

    private Set<String> findExisting(UUID accountId, List<String> keys) {
        Set<String> existing = new HashSet<>();
        for (int i = 0; i < keys.size(); i += IN_CLAUSE_CHUNK) {
            existing.addAll(transactions.findExistingDedupKeys(accountId,
                    keys.subList(i, Math.min(i + IN_CLAUSE_CHUNK, keys.size()))));
        }
        return existing;
    }

    static ImportFormat detect(String text) {
        String head = text.substring(0, Math.min(text.length(), 4096)).toUpperCase(Locale.ROOT);
        return head.contains("OFXHEADER") || head.contains("<OFX>") ? ImportFormat.OFX : ImportFormat.CSV;
    }
}
