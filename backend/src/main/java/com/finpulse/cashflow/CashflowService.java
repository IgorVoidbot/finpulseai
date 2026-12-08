package com.finpulse.cashflow;

import com.finpulse.account.Account;
import com.finpulse.account.AccountRepository;
import com.finpulse.account.AccountType;
import com.finpulse.bill.PaymentMethod;
import com.finpulse.bill.RecurringBillRepository;
import com.finpulse.config.TimeConfig;
import com.finpulse.engine.cashflow.BillReconciler;
import com.finpulse.engine.cashflow.CardInvoiceCalculator;
import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.CheckingAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown;
import com.finpulse.engine.cashflow.SafeToInvestEngine;
import com.finpulse.engine.cashflow.SafeToInvestInput;
import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.event.FinancialDataChanged;
import com.finpulse.shared.event.UserDeleted;
import com.finpulse.shared.time.BankingCalendar;
import com.finpulse.transaction.TransactionCategory;
import com.finpulse.transaction.TransactionRepository;
import com.finpulse.user.FinancialProfile;
import com.finpulse.user.FinancialProfileRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Monta o snapshot do usuário, executa o {@link SafeToInvestEngine} e mantém um cache por usuário.
 *
 * <p>Regras do cache:
 * <ul>
 *   <li><b>Virada do dia:</b> cada entrada guarda a data de referência e só é servida se ela for igual a hoje
 *       (D muda à meia-noite mesmo sem nenhuma escrita). Além disso, expira em 15 minutos.</li>
 *   <li><b>Invalidação após o commit:</b> {@link FinancialDataChanged} é tratado em
 *       {@link TransactionPhase#AFTER_COMMIT}, nunca no meio da transação de escrita.</li>
 *   <li><b>Corrida leitura × escrita:</b> um GET que leu o banco antes do commit poderia gravar o resultado
 *       antigo depois da invalidação. Cada invalidação incrementa uma geração por usuário; o GET só grava se a
 *       geração não mudou desde antes da leitura (checagem atômica via {@code asMap().compute}).</li>
 * </ul>
 */
@Service
public class CashflowService {

    /** Janela de transações recentes para médias e reconciliação; faturas têm histórico próprio. */
    static final int TRANSACTION_WINDOW_DAYS = 150;

    private record Snapshot(SafeToInvestInput input, List<Tx> invoiceTransactions) { }

    private record Cached(LocalDate day, SafeBalanceBreakdown value) {
    }

    private final FinancialProfileRepository profiles;
    private final AccountRepository accounts;
    private final RecurringBillRepository bills;
    private final TransactionRepository transactions;
    private final SafeToInvestEngine engine;
    private final Clock clock;
    private final Cache<UUID, Cached> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(15))
            .maximumSize(10_000)
            .build();
    /** Geração de invalidação por usuário (ver javadoc da classe). Cresce 1 entrada (UUID + long) por usuário. */
    private final ConcurrentHashMap<UUID, AtomicLong> generations = new ConcurrentHashMap<>();

    public CashflowService(FinancialProfileRepository profiles, AccountRepository accounts,
            RecurringBillRepository bills, TransactionRepository transactions, BankingCalendar calendar,
            Clock clock) {
        this.profiles = profiles;
        this.accounts = accounts;
        this.bills = bills;
        this.transactions = transactions;
        this.engine = new SafeToInvestEngine(calendar, new BillReconciler(), new CardInvoiceCalculator());
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SafeBalanceBreakdown safeBalance(UUID userId) {
        LocalDate today = LocalDate.now(clock);
        Cached cached = cache.getIfPresent(userId);
        if (cached != null && cached.day().equals(today)) {
            return cached.value();
        }
        long generationBefore = generation(userId).get();
        Snapshot snapshot = snapshot(userId, today);
        SafeBalanceBreakdown result = engine.calculate(snapshot.input(), snapshot.invoiceTransactions());
        Cached fresh = new Cached(today, result);
        cache.asMap().compute(userId, (id, current) -> {
            // Sem geração = usuário apagado durante a leitura: não regrava nada para ele.
            AtomicLong g = generations.get(id);
            return g != null && g.get() == generationBefore ? fresh : current;
        });
        return result;
    }

    /**
     * Invalida o cache do usuário depois do commit. {@code fallbackExecution} cobre publicações feitas fora de
     * transação (ex.: testes ou serviços futuros), que são tratadas na hora.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onFinancialDataChanged(FinancialDataChanged event) {
        generation(event.userId()).incrementAndGet();
        cache.invalidate(event.userId());
    }

    /** Exclusão do usuário (LGPD): descarta o valor e a geração dele, sem tocar nos outros usuários. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onUserDeleted(UserDeleted event) {
        generations.remove(event.userId());
        cache.invalidate(event.userId());
    }

    /** Só para testes: o cache tem um valor para o usuário? */
    boolean isCached(UUID userId) {
        return cache.getIfPresent(userId) != null;
    }

    boolean hasGeneration(UUID userId) {
        return generations.containsKey(userId);
    }

    private AtomicLong generation(UUID userId) {
        return generations.computeIfAbsent(userId, id -> new AtomicLong());
    }

    private Snapshot snapshot(UUID userId, LocalDate today) {
        FinancialProfile profile = profiles.findById(userId)
                .orElseThrow(() -> new NotFoundException("Perfil não encontrado."));
        if (profile.getPayday() == null) {
            throw new BusinessRuleException(
                    "Complete seu perfil (salário líquido e dia do pagamento) para calcular o Saldo Livre.");
        }
        List<Account> userAccounts = accounts.findAllByUserIdOrderByCreatedAtAsc(userId);
        Map<UUID, AccountType> typeById = userAccounts.stream()
                .collect(Collectors.toMap(Account::getId, Account::getType, (a, b) -> a));

        // Somente CHECKING compõe S: reserva e investimentos nunca são "liberados" (PRD §4.1).
        List<CheckingAccount> checking = userAccounts.stream()
                .filter(a -> a.getType() == AccountType.CHECKING)
                .map(a -> new CheckingAccount(a.getId(), a.getName(), a.getBalance(),
                        a.getBalanceUpdatedAt().atZone(TimeConfig.BRAZIL).toLocalDate()))
                .toList();
        List<CardAccount> cards = userAccounts.stream()
                .filter(a -> a.getType() == AccountType.CREDIT_CARD)
                .map(a -> new CardAccount(a.getId(), a.getName(), a.getClosingDay(), a.getDueDay()))
                .toList();
        List<BillDefinition> billDefs = bills.findAllByUserIdAndActiveTrue(userId).stream()
                .map(b -> new BillDefinition(b.getId(), b.getName(), b.getAmount(), b.getDueDay(),
                        b.getPaymentMethod() == PaymentMethod.CREDIT_CARD, b.getMatchKeyword()))
                .toList();
        LocalDate recentFrom = today.minusDays(TRANSACTION_WINDOW_DAYS);
        var rows = cards.isEmpty()
                ? transactions.findAllByUserIdAndOccurredOnBetween(userId, recentFrom, today)
                : transactions.findCashflowWithInvoiceHistory(userId, recentFrom, today,
                        cards.stream().map(CardAccount::id).toList(), TransactionCategory.CREDIT_CARD_PAYMENT);
        List<Tx> txs = rows.stream()
                .filter(t -> typeById.containsKey(t.getAccountId()))
                .map(t -> new Tx(t.getAccountId(), typeById.get(t.getAccountId()), t.getOccurredOn(), t.getAmount(),
                        t.getCategory(), t.getNormalizedDescription()))
                .toList();

        List<Tx> recent = txs.stream().filter(t -> !t.date().isBefore(recentFrom)).toList();
        var input = new SafeToInvestInput(today, profile.getPayday(), checking, cards, billDefs, recent,
                transactions.findEarliestOccurredOn(userId).orElse(null), estimates(profile),
                essentialCategories(), profile.getSafetyFloor(), profile.getSafetyPercent());
        return new Snapshot(input, txs);
    }

    private static Map<TransactionCategory, BigDecimal> estimates(FinancialProfile p) {
        Map<TransactionCategory, BigDecimal> map = new EnumMap<>(TransactionCategory.class);
        putIfPresent(map, TransactionCategory.GROCERIES, p.getEstimateGroceriesMonthly());
        putIfPresent(map, TransactionCategory.MEALS, p.getEstimateMealsMonthly());
        putIfPresent(map, TransactionCategory.TRANSPORT, p.getEstimateTransportMonthly());
        putIfPresent(map, TransactionCategory.HEALTH, p.getEstimateHealthMonthly());
        return map;
    }

    private static void putIfPresent(Map<TransactionCategory, BigDecimal> map, TransactionCategory c,
            BigDecimal value) {
        if (value != null) {
            map.put(c, value);
        }
    }

    private static Set<TransactionCategory> essentialCategories() {
        Set<TransactionCategory> set = EnumSet.noneOf(TransactionCategory.class);
        for (TransactionCategory c : TransactionCategory.values()) {
            if (c.isEssentialByDefault()) {
                set.add(c);
            }
        }
        return set;
    }
}
