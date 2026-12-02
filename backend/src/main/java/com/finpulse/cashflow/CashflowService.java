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
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Monta o snapshot do usuário, executa o {@link SafeToInvestEngine} e mantém um cache por usuário
 * invalidado após o commit de qualquer escrita que afete o cálculo ({@link FinancialDataChanged}).
 */
@Service
public class CashflowService {

    /** Janela de transações carregada: cobre médias de 30 dias e as faturas absorvedoras do cartão. */
    static final int TRANSACTION_WINDOW_DAYS = 150;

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
        SafeBalanceBreakdown result = engine.calculate(snapshot(userId, today));
        cache.put(userId, new Cached(today, result));
        return result;
    }

    @TransactionalEventListener(fallbackExecution = true)
    void onFinancialDataChanged(FinancialDataChanged event) {
        cache.invalidate(event.userId());
    }

    private SafeToInvestInput snapshot(UUID userId, LocalDate today) {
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
        List<Tx> txs = transactions
                .findAllByUserIdAndOccurredOnBetween(userId, today.minusDays(TRANSACTION_WINDOW_DAYS), today)
                .stream()
                .filter(t -> typeById.containsKey(t.getAccountId()))
                .map(t -> new Tx(t.getAccountId(), typeById.get(t.getAccountId()), t.getOccurredOn(), t.getAmount(),
                        t.getCategory(), t.getNormalizedDescription()))
                .toList();

        return new SafeToInvestInput(today, profile.getPayday(), checking, cards, billDefs, txs,
                transactions.findEarliestOccurredOn(userId).orElse(null), estimates(profile),
                essentialCategories(), profile.getSafetyFloor(), profile.getSafetyPercent());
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
