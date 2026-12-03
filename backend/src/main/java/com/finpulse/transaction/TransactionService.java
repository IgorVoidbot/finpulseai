package com.finpulse.transaction;

import com.finpulse.account.Account;
import com.finpulse.account.AccountService;
import com.finpulse.account.AccountType;
import com.finpulse.config.TimeConfig;
import com.finpulse.categorization.CategorizationService;
import com.finpulse.categorization.Categorizer;
import com.finpulse.categorization.MerchantKeyExtractor;
import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.money.Money;
import com.finpulse.shared.text.TextNormalizer;
import com.finpulse.transaction.TransactionDtos.CreateTransactionRequest;
import com.finpulse.transaction.TransactionDtos.Direction;
import com.finpulse.transaction.TransactionDtos.PageResponse;
import com.finpulse.transaction.TransactionDtos.TransactionResponse;
import com.finpulse.transaction.TransactionDtos.UpdateCategoryRequest;
import com.finpulse.transaction.TransactionDtos.UpdateCategoryResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import com.finpulse.shared.event.FinancialDataChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {

    public static final int MAX_PAGE_SIZE = 200;

    private final TransactionRepository transactions;
    private final AccountService accountService;
    private final CategorizationService categorization;
    private final ApplicationEventPublisher events;

    public TransactionService(TransactionRepository transactions, AccountService accountService,
            CategorizationService categorization, ApplicationEventPublisher events) {
        this.events = events;
        this.transactions = transactions;
        this.accountService = accountService;
        this.categorization = categorization;
    }

    /**
     * Lançamento manual. Em conta corrente ou reserva, ajusta o saldo da conta na mesma transação do banco, com
     * lock na conta (sem atualização perdida entre lançamentos simultâneos): gasto subtrai, entrada soma.
     * <p>Só ajusta se o lançamento não for anterior ao dia da última confirmação do saldo
     * ({@code balanceUpdatedAt}, em Brasília): um gasto de antes disso já está contido no saldo informado
     * (ou no OFX) e descontá-lo de novo seria contagem dupla. Cartão de crédito não mexe em saldo: entra na
     * fatura. Importações (CSV/OFX) seguem as regras próprias do {@code ImportService}.
     */
    @Transactional
    public TransactionResponse createManual(UUID userId, CreateTransactionRequest req) {
        Account account = accountService.lockOwned(userId, req.accountId());
        BigDecimal magnitude = Money.normalize(req.amount());
        BigDecimal signed = req.direction() == Direction.EXPENSE ? magnitude.negate() : magnitude;
        String description = req.description().strip();
        String normalized = TextNormalizer.normalize(description);

        TransactionCategory category;
        CategorySource source;
        if (req.category() != null) {
            category = req.category();
            source = CategorySource.MANUAL;
        } else {
            Categorizer.Result r = categorization.categorize(normalized, signed, categorization.userRules(userId));
            category = r.category();
            source = r.source();
        }
        Transaction t = new Transaction(userId, req.accountId(), null, req.occurredOn(), signed, description,
                normalized, category, source, TransactionSource.MANUAL, null, "MANUAL:" + UUID.randomUUID());
        Transaction saved = transactions.save(t);
        if (adjustsBalance(account, req.occurredOn())) {
            account.applyDelta(signed);
        }
        events.publishEvent(new FinancialDataChanged(userId));
        return TransactionResponse.from(saved);
    }

    static boolean adjustsBalance(Account account, LocalDate occurredOn) {
        boolean cashAccount = account.getType() == AccountType.CHECKING || account.getType() == AccountType.RESERVE;
        LocalDate confirmedOn = account.getBalanceUpdatedAt().atZone(TimeConfig.BRAZIL).toLocalDate();
        return cashAccount && !occurredOn.isBefore(confirmedOn);
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> list(UUID userId, UUID accountId, TransactionCategory category,
            LocalDate from, LocalDate to, int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException("A data inicial deve ser anterior ou igual à final.");
        }
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        Specification<Transaction> spec = (root, q, cb) -> cb.equal(root.get("userId"), userId);
        if (accountId != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("accountId"), accountId));
        }
        if (category != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("category"), category));
        }
        if (from != null) {
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("occurredOn"), from));
        }
        if (to != null) {
            spec = spec.and((root, q, cb) -> cb.lessThanOrEqualTo(root.get("occurredOn"), to));
        }
        PageRequest pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.desc("occurredOn"), Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return PageResponse.from(transactions.findAll(spec, pageable).map(TransactionResponse::from));
    }

    @Transactional
    public UpdateCategoryResponse updateCategory(UUID userId, UUID transactionId, UpdateCategoryRequest req) {
        Transaction t = transactions.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new NotFoundException("Transação não encontrada."));
        String learnedKeyword = null;
        int reapplied = 0;
        if (req.learnRule()) {
            String keyword = req.keyword() != null
                    ? req.keyword()
                    : MerchantKeyExtractor.extract(t.getNormalizedDescription()).orElseThrow(() ->
                            new BusinessRuleException(
                                    "Não foi possível identificar o estabelecimento. Informe a palavra-chave."));
            var learned = categorization.learn(userId, keyword, req.category());
            learnedKeyword = learned.keyword();
            reapplied = learned.reappliedCount();
            // learn() limpa o contexto de persistência; recarrega antes de aplicar a categoria manual.
            t = transactions.findByIdAndUserId(transactionId, userId).orElseThrow();
        }
        t.changeCategory(req.category(), CategorySource.MANUAL);
        transactions.flush();
        events.publishEvent(new FinancialDataChanged(userId));
        return new UpdateCategoryResponse(TransactionResponse.from(t), learnedKeyword, reapplied);
    }
}
