package com.finpulse.engine.cashflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.CheckingAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.AverageBasis;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.EssentialItem;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Reason;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.ReasonCode;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Status;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.SafetyMarginBasis;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Warning;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.transaction.TransactionCategory;
import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/*
 * Casos (PRD §6.2.4 + TASKS S2-05): cenário completo conferido à mão; saldo insuficiente (retorno zero e
 * aviso com déficit); saldo zero sem dados; resultado exatamente zero na fronteira; véspera do salário (D = 1);
 * hoje = dia do salário; virada de ano; primeiro mês sem histórico (estimativas, com arredondamento de centavos);
 * histórico parcial (14–29 dias); conta fixa no cartão não deduzida em dobro; fatura que vence depois do
 * salário não deduzida; margem pelo piso vs. percentual; saldo desatualizado; validação da entrada.
 * Invariante verificada em todos: cada total é a soma exata das parcelas e safe = max(0, S − total).
 */
class SafeToInvestEngineTest {

    private static final Set<TransactionCategory> ESSENTIALS = EnumSet.of(TransactionCategory.GROCERIES,
            TransactionCategory.MEALS, TransactionCategory.TRANSPORT, TransactionCategory.HEALTH);
    private static final UUID CHECKING_ID = UUID.randomUUID();
    private static final UUID CARD_ID = UUID.randomUUID();
    private static final CardAccount CARD = new CardAccount(CARD_ID, "Cartão", 3, 10);

    private final SafeToInvestEngine engine = new SafeToInvestEngine();

    // ---------- builders ----------

    private static final class Scenario {
        LocalDate today = LocalDate.of(2026, 3, 10);
        int payday = 5;
        BigDecimal balance = new BigDecimal("5000.00");
        LocalDate balanceAsOf = null;
        boolean hasChecking = true;
        List<CardAccount> cards = new ArrayList<>();
        List<BillDefinition> bills = new ArrayList<>();
        List<Tx> txs = new ArrayList<>();
        LocalDate historyStart = LocalDate.of(2026, 1, 1);
        Map<TransactionCategory, BigDecimal> estimates = new EnumMap<>(TransactionCategory.class);
        BigDecimal floor = new BigDecimal("50.00");
        BigDecimal percent = new BigDecimal("0.10");

        SafeToInvestInput build() {
            List<CheckingAccount> accounts = hasChecking
                    ? List.of(new CheckingAccount(CHECKING_ID, "Corrente", balance,
                    balanceAsOf != null ? balanceAsOf : today))
                    : List.of();
            return new SafeToInvestInput(today, payday, accounts, cards, bills, txs, historyStart, estimates,
                    ESSENTIALS, floor, percent);
        }
    }

    private static Tx spend(String date, String amount, TransactionCategory category) {
        return new Tx(CHECKING_ID, AccountType.CHECKING, LocalDate.parse(date), new BigDecimal(amount).negate(),
                category, category.name());
    }

    private static Tx cardSpend(String date, String amount, TransactionCategory category, String desc) {
        return new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.parse(date), new BigDecimal(amount).negate(),
                category, desc);
    }

    private static BillDefinition bill(String name, String amount, int dueDay, boolean card, String keyword) {
        return new BillDefinition(UUID.randomUUID(), name, new BigDecimal(amount), dueDay, card, keyword);
    }

    private static EssentialItem item(SafeBalanceBreakdown b, TransactionCategory c) {
        return b.essentials().stream().filter(i -> i.category() == c).findFirst().orElseThrow();
    }

    private static List<WarningCode> codes(SafeBalanceBreakdown b) {
        return b.warnings().stream().map(Warning::code).toList();
    }

    /**
     * Invariantes de auditabilidade válidas para qualquer resultado. Desde 10/12/2026 (I3 do PRD §12.2), o resultado
     * indeterminado tem invariantes próprias: V, B, total e Saldo Livre nulos, com um motivo por categoria sem dados,
     * e os componentes conhecidos continuam sendo a soma exata das parcelas. As do resultado calculado não mudaram.
     */
    private static void assertConsistent(SafeBalanceBreakdown b) {
        BigDecimal s = b.balances().stream().map(SafeBalanceBreakdown.BalanceItem::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal f = b.invoices().stream().map(CardInvoiceCalculator.CardInvoice::pending)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal c = b.bills().stream().map(BillReconciler.PendingBill::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long unknown = b.essentials().stream().filter(i -> i.basis() == AverageBasis.NO_DATA).count();
        if (b.status() == Status.INDETERMINATE) {
            assertThat(unknown).isPositive();
            assertThat(b.reasons()).hasSize((int) unknown);
            assertThat(b.availableBalance()).isEqualByComparingTo(s);
            assertThat(b.invoicesTotal()).isEqualByComparingTo(f);
            assertThat(b.billsTotal()).isEqualByComparingTo(c);
            assertThat(b.essentialTotal()).isNull();
            assertThat(b.safetyMargin()).isNull();
            assertThat(b.totalCommitments()).isNull();
            assertThat(b.safeToInvest()).isNull();
            for (EssentialItem i : b.essentials()) {
                if (i.basis() == AverageBasis.NO_DATA) {
                    assertThat(i.projected()).isNull();
                    assertThat(i.dailyAverage()).isNull();
                    assertThat(i.baseAmount()).isNull();
                }
            }
            return;
        }
        assertThat(b.status()).isEqualTo(Status.COMPUTED);
        assertThat(unknown).isZero();
        assertThat(b.reasons()).isEmpty();
        BigDecimal v = b.essentials().stream().map(EssentialItem::projected).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(b.availableBalance()).isEqualByComparingTo(s);
        assertThat(b.invoicesTotal()).isEqualByComparingTo(f);
        assertThat(b.billsTotal()).isEqualByComparingTo(c);
        assertThat(b.essentialTotal()).isEqualByComparingTo(v);
        assertThat(b.totalCommitments()).isEqualByComparingTo(f.add(c).add(v).add(b.safetyMargin()));
        assertThat(b.safeToInvest()).isEqualByComparingTo(s.subtract(b.totalCommitments()).max(BigDecimal.ZERO));
        assertThat(b.safeToInvest().signum()).isGreaterThanOrEqualTo(0);
        for (BigDecimal money : List.of(b.availableBalance(), b.invoicesTotal(), b.billsTotal(), b.essentialTotal(),
                b.safetyMargin(), b.totalCommitments(), b.safeToInvest())) {
            assertThat(money.scale()).isEqualTo(2);
        }
        for (EssentialItem i : b.essentials()) {
            // D-07 (09/12/2026): a projeção vem da base, arredondada só no total. Antes, o invariante era
            // projected == dailyAverage × days (decisão de 2026-12-02, revista); a média agora é só informativa.
            assertThat(i.projected()).isEqualByComparingTo(Money.normalize(i.baseAmount()
                    .multiply(BigDecimal.valueOf(i.days())).divide(BigDecimal.valueOf(i.baseDays()), Money.MC)));
            assertThat(i.dailyAverage()).isEqualByComparingTo(Money.normalize(
                    i.baseAmount().divide(BigDecimal.valueOf(i.baseDays()), Money.MC)));
        }
    }

    private SafeBalanceBreakdown run(Scenario s) {
        SafeBalanceBreakdown b = engine.calculate(s.build());
        assertConsistent(b);
        return b;
    }

    /** Cenário completo usado por vários testes. */
    private static Scenario fullScenario() {
        Scenario s = new Scenario();
        s.cards.add(CARD);
        // Fatura de março: compras em [03/02, 03/03) = 800,00, vence 10/03 (= hoje, ainda não vencida).
        s.txs.add(cardSpend("2026-02-15", "500.00", TransactionCategory.SHOPPING, "LOJA"));
        s.txs.add(cardSpend("2026-02-28", "300.00", TransactionCategory.LEISURE, "CINEMA"));
        // Contas fixas: Luz (pendente, vence 20/03) e Aluguel (pago em 08/03).
        s.bills.add(bill("Luz", "150.00", 20, false, "ENEL"));
        s.bills.add(bill("Aluguel", "1200.00", 8, false, "ALUGUEL"));
        s.txs.add(new Tx(CHECKING_ID, AccountType.CHECKING, LocalDate.of(2026, 3, 8), new BigDecimal("-1200.00"),
                TransactionCategory.BILLS, "PIX ENVIADO ALUGUEL APTO"));
        // Essenciais na janela de 30 dias [09/02, 10/03]:
        s.txs.add(spend("2026-02-08", "500.00", TransactionCategory.GROCERIES)); // fora da janela
        s.txs.add(spend("2026-02-09", "400.00", TransactionCategory.GROCERIES)); // primeiro dia da janela
        s.txs.add(spend("2026-03-10", "500.00", TransactionCategory.GROCERIES)); // hoje, conta
        s.txs.add(spend("2026-03-01", "450.00", TransactionCategory.MEALS));
        s.txs.add(spend("2026-03-02", "100.00", TransactionCategory.HEALTH));
        s.txs.add(new Tx(CHECKING_ID, AccountType.CHECKING, LocalDate.of(2026, 3, 3), new BigDecimal("40.00"),
                TransactionCategory.HEALTH, "ESTORNO FARMACIA"));
        return s;
    }

    // ---------- testes ----------

    @Test
    void fullScenarioMatchesHandCalculation() {
        SafeBalanceBreakdown b = run(fullScenario());

        // Salário dia 5: abril antecipado para 02/04 (05 domingo, 04 sábado, 03 Sexta-feira Santa).
        assertThat(b.nextPayday()).isEqualTo(LocalDate.of(2026, 4, 2));
        assertThat(b.cycleStart()).isEqualTo(LocalDate.of(2026, 3, 5));
        assertThat(b.daysRemaining()).isEqualTo(23); // 21 dias até 31/03 + 2

        assertThat(b.invoicesTotal()).isEqualByComparingTo("800.00");
        assertThat(b.billsTotal()).isEqualByComparingTo("150.00");
        assertThat(b.bills()).singleElement().satisfies(p -> assertThat(p.name()).isEqualTo("Luz"));

        // Mercado: 900,00 / 30 = 30,00/dia × 23 = 690,00
        assertThat(item(b, TransactionCategory.GROCERIES).dailyAverage()).isEqualByComparingTo("30.00");
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("690.00");
        // Refeições: 450,00 / 30 = 15,00 × 23 = 345,00
        assertThat(item(b, TransactionCategory.MEALS).projected()).isEqualByComparingTo("345.00");
        // Transporte: sem gastos → 0
        assertThat(item(b, TransactionCategory.TRANSPORT).projected()).isEqualByComparingTo("0.00");
        // Saúde: 100,00 − 40,00 de estorno = 60,00 / 30 = 2,00 × 23 = 46,00
        assertThat(item(b, TransactionCategory.HEALTH).projected()).isEqualByComparingTo("46.00");
        assertThat(b.essentialTotal()).isEqualByComparingTo("1081.00");
        assertThat(b.essentials()).allSatisfy(i -> assertThat(i.basis()).isEqualTo(AverageBasis.HISTORY));

        // B = max(50,00; 10% × (800 + 150 + 1081 = 2031,00)) = 203,10
        assertThat(b.safetyMargin()).isEqualByComparingTo("203.10");
        assertThat(b.safetyMarginBasis()).isEqualTo(SafetyMarginBasis.PERCENT);
        assertThat(b.totalCommitments()).isEqualByComparingTo("2234.10");
        assertThat(b.safeToInvest()).isEqualByComparingTo("2765.90");
        assertThat(b.warnings()).isEmpty();
    }

    @Test
    void insufficientBalanceReturnsZeroWithDeficitWarning() {
        Scenario s = fullScenario();
        s.balance = new BigDecimal("300.00");
        SafeBalanceBreakdown b = run(s);

        assertThat(b.safeToInvest()).isEqualByComparingTo("0.00");
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.COMMITMENTS_EXCEED_BALANCE)
                .singleElement().satisfies(w -> {
                    assertThat(w.amount()).isEqualByComparingTo("1934.10"); // 2234,10 − 300,00
                    assertThat(w.message()).contains("R$ 1.934,10");
                });
    }

    /**
     * Expectativa alterada em 10/12/2026 (I3 do PRD §12.2, antecipado da S7-10 a pedido do fundador; R-36): sem
     * nenhum dado, o resultado era "0.00" calculado, com margem de 50,00 pelo piso. Agora V é desconhecido, então o
     * resultado é indeterminado ({@code null}), e só o déficit mínimo certo (o piso da margem) continua avisado.
     */
    @Test
    void zeroBalanceWithoutAnyDataIsIndeterminateWithMinimumDeficit() {
        Scenario s = new Scenario();
        s.balance = BigDecimal.ZERO;
        s.historyStart = null;
        SafeBalanceBreakdown b = run(s);

        assertThat(b.status()).isEqualTo(Status.INDETERMINATE);
        assertThat(b.safeToInvest()).isNull();
        assertThat(b.essentials()).allSatisfy(i -> assertThat(i.basis()).isEqualTo(AverageBasis.NO_DATA));
        assertThat(b.safetyMargin()).isNull();
        assertThat(codes(b)).contains(WarningCode.SHORT_HISTORY, WarningCode.COMMITMENTS_EXCEED_BALANCE)
                .filteredOn(c -> c == WarningCode.MISSING_ESTIMATE).hasSize(4);
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.COMMITMENTS_EXCEED_BALANCE)
                .singleElement().satisfies(w -> assertThat(w.amount()).isEqualByComparingTo("50.00"));
    }

    // ---------- I3 (PRD §12.2; parte da S7-10 antecipada em 10/12/2026, R-36) ----------

    @Test
    void unknownEssentialMakesTheResultIndeterminate() {
        Scenario s = new Scenario();
        s.historyStart = null;
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("900.00"));
        s.estimates.put(TransactionCategory.MEALS, new BigDecimal("300.00"));
        s.estimates.put(TransactionCategory.HEALTH, BigDecimal.ZERO);
        SafeBalanceBreakdown b = run(s);

        assertThat(b.status()).isEqualTo(Status.INDETERMINATE);
        assertThat(b.safeToInvest()).as("desconhecido não é zero nem o saldo inteiro").isNull();
        assertThat(b.essentialTotal()).isNull();
        assertThat(b.safetyMargin()).isNull();
        assertThat(b.safetyMarginBasis()).isNull();
        assertThat(b.totalCommitments()).isNull();
        // Componentes conhecidos continuam com valor.
        assertThat(b.availableBalance()).isEqualByComparingTo("5000.00");
        assertThat(b.invoicesTotal()).isEqualByComparingTo("0.00");
        assertThat(b.billsTotal()).isEqualByComparingTo("0.00");
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("690.00");
        EssentialItem transport = item(b, TransactionCategory.TRANSPORT);
        assertThat(transport.basis()).isEqualTo(AverageBasis.NO_DATA);
        assertThat(transport.projected()).isNull();
        assertThat(transport.dailyAverage()).isNull();
        assertThat(transport.baseAmount()).isNull();
        assertThat(b.reasons()).singleElement().satisfies(r -> {
            assertThat(r.code()).isEqualTo(ReasonCode.ESSENTIAL_WITHOUT_DATA);
            assertThat(r.category()).isEqualTo(TransactionCategory.TRANSPORT);
            assertThat(r.message()).contains("transporte");
        });
    }

    @Test
    void everyUnknownCategoryHasItsOwnReason() {
        Scenario s = new Scenario();
        s.historyStart = null;
        SafeBalanceBreakdown b = run(s);
        assertThat(b.status()).isEqualTo(Status.INDETERMINATE);
        assertThat(b.reasons()).extracting(Reason::category).containsExactly(TransactionCategory.GROCERIES,
                TransactionCategory.MEALS, TransactionCategory.TRANSPORT, TransactionCategory.HEALTH);
        assertThat(b.reasons()).extracting(Reason::code).containsOnly(ReasonCode.ESSENTIAL_WITHOUT_DATA);
    }

    @Test
    void computedResultsHaveStatusComputedAndNoReasons() {
        SafeBalanceBreakdown full = run(fullScenario());
        assertThat(full.status()).isEqualTo(Status.COMPUTED);
        assertThat(full.reasons()).isEmpty();

        // Zero calculado continua "0.00" e COMPUTED, distinguível do indeterminado (PRD §12.2, teste c).
        Scenario poor = fullScenario();
        poor.balance = new BigDecimal("300.00");
        SafeBalanceBreakdown zero = run(poor);
        assertThat(zero.status()).isEqualTo(Status.COMPUTED);
        assertThat(zero.safeToInvest()).isEqualByComparingTo("0.00");
    }

    @Test
    void explicitZeroEstimatesAreKnownAndComputed() {
        Scenario s = new Scenario();
        s.historyStart = null;
        for (TransactionCategory c : ESSENTIALS) {
            s.estimates.put(c, BigDecimal.ZERO);
        }
        SafeBalanceBreakdown b = run(s);
        assertThat(b.status()).isEqualTo(Status.COMPUTED);
        assertThat(b.safeToInvest()).isEqualByComparingTo("4950.00");
        assertThat(b.reasons()).isEmpty();
    }

    @Test
    void indeterminateStillWarnsWhenKnownCommitmentsAlreadyExceedTheBalance() {
        Scenario s = new Scenario();
        s.historyStart = null;
        s.balance = new BigDecimal("100.00");
        s.bills.add(bill("Luz", "150.00", 20, false, "ENEL"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.safeToInvest()).isNull();
        // Piso conhecido: 150,00 + max(50,00; 10% de 150,00) = 200,00 → faltam ao menos 100,00, sem os essenciais.
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.COMMITMENTS_EXCEED_BALANCE)
                .singleElement().satisfies(w -> {
                    assertThat(w.amount()).isEqualByComparingTo("100.00");
                    assertThat(w.message()).contains("pelo menos R$ 100,00");
                });

        s.balance = new BigDecimal("200.00");
        assertThat(codes(run(s))).doesNotContain(WarningCode.COMMITMENTS_EXCEED_BALANCE);
    }

    @Test
    void exactlyZeroAtBoundaryHasNoDeficitWarning() {
        Scenario s = fullScenario();
        s.balance = new BigDecimal("2234.10");
        SafeBalanceBreakdown b = run(s);
        assertThat(b.safeToInvest()).isEqualByComparingTo("0.00");
        assertThat(codes(b)).doesNotContain(WarningCode.COMMITMENTS_EXCEED_BALANCE);

        s.balance = new BigDecimal("2234.11");
        assertThat(run(s).safeToInvest()).isEqualByComparingTo("0.01");
    }

    @Test
    void dayBeforePaydayProjectsOneDay() {
        Scenario s = new Scenario();
        s.today = LocalDate.of(2026, 4, 1);
        s.historyStart = null;
        s.balance = new BigDecimal("100.00");
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("900.00"));
        s.estimates.put(TransactionCategory.MEALS, BigDecimal.ZERO);
        s.estimates.put(TransactionCategory.TRANSPORT, BigDecimal.ZERO);
        s.estimates.put(TransactionCategory.HEALTH, BigDecimal.ZERO);
        SafeBalanceBreakdown b = run(s);

        assertThat(b.nextPayday()).isEqualTo(LocalDate.of(2026, 4, 2));
        assertThat(b.daysRemaining()).isEqualTo(1);
        // 900/30 = 30,00 × 1 = 30,00; B = piso 50,00; total 80,00 → 100,00 − 80,00 = 20,00
        assertThat(b.safeToInvest()).isEqualByComparingTo("20.00");
        assertThat(codes(b)).containsExactly(WarningCode.SHORT_HISTORY);
    }

    @Test
    void onPaydayTheNextCycleStartsToday() {
        Scenario s = new Scenario();
        s.today = LocalDate.of(2026, 3, 5);
        SafeBalanceBreakdown b = run(s);
        assertThat(b.cycleStart()).isEqualTo(LocalDate.of(2026, 3, 5));
        assertThat(b.nextPayday()).isEqualTo(LocalDate.of(2026, 4, 2));
        assertThat(b.daysRemaining()).isEqualTo(28);
    }

    @Test
    void yearBoundary() {
        Scenario s = new Scenario();
        s.today = LocalDate.of(2026, 12, 20);
        s.bills.add(bill("Seguro", "60.00", 2, false, null)); // vence 02/01/2027, antes do salário de 05/01
        SafeBalanceBreakdown b = run(s);
        assertThat(b.nextPayday()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(b.daysRemaining()).isEqualTo(16); // 11 dias até 31/12 + 5
        assertThat(b.bills()).singleElement()
                .satisfies(p -> assertThat(p.dueDate()).isEqualTo(LocalDate.of(2027, 1, 2)));
    }

    @Test
    void firstMonthUsesEstimatesWithCentRounding() {
        Scenario s = new Scenario();
        s.historyStart = LocalDate.of(2026, 3, 1); // 10 dias de histórico < 14
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("1000.00"));
        s.estimates.put(TransactionCategory.MEALS, new BigDecimal("300.00"));
        s.estimates.put(TransactionCategory.HEALTH, BigDecimal.ZERO);
        // Gastos reais existem mas são ignorados enquanto o histórico é curto.
        s.txs.add(spend("2026-03-05", "999.00", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);

        // Expectativa alterada pela D-07 (adotada pelo fundador em 09/12/2026; achado 7 do Codex, R-37): antes,
        // 33,33 × 23 = 766,59 (média arredondada antes de × D). Agora 1000 × 23 ÷ 30 = 766,666... → 766,67, e a
        // média 33,33 é só informativa.
        assertThat(item(b, TransactionCategory.GROCERIES).dailyAverage()).isEqualByComparingTo("33.33");
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("766.67");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.ESTIMATE);
        // 300/30 = 10,00 × 23 = 230,00
        assertThat(item(b, TransactionCategory.MEALS).projected()).isEqualByComparingTo("230.00");
        assertThat(item(b, TransactionCategory.TRANSPORT).basis()).isEqualTo(AverageBasis.NO_DATA);
        assertThat(item(b, TransactionCategory.HEALTH).basis()).isEqualTo(AverageBasis.ESTIMATE);
        // Expectativa alterada em 10/12/2026 (I3 do PRD §12.2; R-36): transporte sem estimativa deixava V = 996,67,
        // B = 99,67 e livre 3903,66, como se o transporte custasse zero. Agora o resultado é indeterminado. A conta
        // de centavos da D-07 com as quatro categorias conhecidas está em firstMonthWithEveryEstimateRoundsOnlyTheTotal.
        assertThat(b.status()).isEqualTo(Status.INDETERMINATE);
        assertThat(b.safetyMargin()).isNull();
        assertThat(b.safeToInvest()).isNull();
        assertThat(codes(b)).containsExactly(WarningCode.SHORT_HISTORY, WarningCode.MISSING_ESTIMATE);
    }

    @Test
    void firstMonthWithEveryEstimateRoundsOnlyTheTotal() {
        Scenario s = new Scenario();
        s.historyStart = LocalDate.of(2026, 3, 1);
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("1000.00"));
        s.estimates.put(TransactionCategory.MEALS, new BigDecimal("300.00"));
        s.estimates.put(TransactionCategory.TRANSPORT, BigDecimal.ZERO);
        s.estimates.put(TransactionCategory.HEALTH, BigDecimal.ZERO);
        SafeBalanceBreakdown b = run(s);
        // V = 766,67 + 230,00 = 996,67; B = 99,667 → 99,67 (HALF_EVEN); 5000 − 1096,34 = 3903,66.
        assertThat(b.status()).isEqualTo(Status.COMPUTED);
        assertThat(b.essentialTotal()).isEqualByComparingTo("996.67");
        assertThat(b.safetyMargin()).isEqualByComparingTo("99.67");
        assertThat(b.safeToInvest()).isEqualByComparingTo("3903.66");
        assertThat(codes(b)).containsExactly(WarningCode.SHORT_HISTORY);
    }

    /**
     * R-04/R-38 (mitigação até a S7-05): a cobertura do histórico ainda não é comprovada, então uma média de
     * histórico esparso não pode ficar abaixo da estimativa declarada para a categoria. Reproduz o teste manual de
     * 06/12/2026: um extrato com uma compra antiga abriu 27 dias de "histórico" e derrubou mercado de 900,00/mês
     * para 165,00 em 27 dias.
     */
    @Test
    void sparsePartialHistoryNeverProjectsBelowDeclaredEstimate() {
        Scenario s = new Scenario();
        s.historyStart = LocalDate.of(2026, 2, 12); // 12/02 a 10/03 = 27 dias
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("900.00"));
        s.txs.add(spend("2026-03-02", "45.00", TransactionCategory.GROCERIES));
        s.txs.add(spend("2026-03-10", "120.00", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);
        // Histórico: 165,00 / 27 = 6,11/dia. Estimativa: 900,00 / 30 = 30,00/dia × 23 = 690,00.
        assertThat(item(b, TransactionCategory.GROCERIES).dailyAverage()).isEqualByComparingTo("30.00");
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("690.00");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.ESTIMATE);
        assertThat(b.warnings()).singleElement().satisfies(w -> assertThat(w.message())
                .contains("27 dias").contains("usamos a estimativa"));
    }

    // --- D-07 (adotada pelo fundador em 09/12/2026; achado 7 do Codex, R-37) ------------------------------------
    // Projeção = normalize(base × D ÷ dias da base), com arredondamento só no total. A média diária é informativa.
    // Cenário padrão: hoje 10/03/2026, salário dia 5 antecipado para 02/04 (Sexta-feira Santa) → D = 23.

    @Test
    void estimateFloorIsNotRoundedBeforeProjection() {
        Scenario s = new Scenario(); // histórico completo
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("100.00"));
        s.txs.add(spend("2026-03-01", "30.00", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);
        // Piso: 100,00 × 23 ÷ 30 = 76,666... → 76,67. Antes: 3,33 × 23 = 76,59 (R$ 0,08 abaixo do declarado).
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("76.67");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.ESTIMATE);
        assertThat(item(b, TransactionCategory.GROCERIES).dailyAverage()).as("informativa").isEqualByComparingTo("3.33");
    }

    @Test
    void estimateFloorComparesExactRatesNotRoundedOnes() {
        Scenario s = new Scenario();
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("100.00"));
        s.txs.add(spend("2026-03-01", "99.90", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);
        // Histórico 99,90 ÷ 30 = 3,33/dia; estimativa 100,00 ÷ 30 = 3,333.../dia. Arredondadas, empatam e o histórico
        // ficava (3,33 × 23 = 76,59). Exatas, a estimativa é maior: 100,00 × 23 ÷ 30 = 76,67.
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.ESTIMATE);
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("76.67");
    }

    @Test
    void historyProjectionRoundsOnlyTheTotal() {
        Scenario s = new Scenario();
        s.txs.add(spend("2026-03-01", "100.00", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);
        // 100,00 × 23 ÷ 30 = 76,666... → 76,67. Antes: 3,33 × 23 = 76,59.
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("76.67");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.HISTORY);
    }

    @Test
    void partialHistoryProjectionRoundsOnlyTheTotal() {
        Scenario s = new Scenario();
        s.historyStart = LocalDate.of(2026, 2, 18); // 18/02 a 10/03 = 21 dias
        s.txs.add(spend("2026-03-01", "10.00", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);
        // 10,00 × 23 ÷ 21 = 10,952... → 10,95. Antes: 0,48 × 23 = 11,04 (o arredondamento da média ia para cima).
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("10.95");
        assertThat(item(b, TransactionCategory.GROCERIES).dailyAverage()).as("informativa").isEqualByComparingTo("0.48");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.PARTIAL_HISTORY);
    }

    @Test
    void refundsThatCancelSpendingStillRespectEstimateFloor() {
        Scenario s = new Scenario();
        s.estimates.put(TransactionCategory.HEALTH, new BigDecimal("150.00"));
        s.txs.add(spend("2026-03-01", "80.00", TransactionCategory.HEALTH));
        s.txs.add(new Tx(CHECKING_ID, AccountType.CHECKING, LocalDate.of(2026, 3, 3), new BigDecimal("80.00"),
                TransactionCategory.HEALTH, "ESTORNO FARMACIA"));
        SafeBalanceBreakdown b = run(s);
        // Gasto líquido zero no histórico; o piso de 150,00 / 30 = 5,00 × 23 = 115,00 prevalece.
        assertThat(item(b, TransactionCategory.HEALTH).projected()).isEqualByComparingTo("115.00");
        assertThat(item(b, TransactionCategory.HEALTH).basis()).isEqualTo(AverageBasis.ESTIMATE);
    }

    @Test
    void fullHistoryBelowEstimateAlsoUsesEstimate() {
        Scenario s = new Scenario(); // historyStart em 01/01: histórico completo
        s.estimates.put(TransactionCategory.MEALS, new BigDecimal("300.00"));
        s.txs.add(spend("2026-03-01", "60.00", TransactionCategory.MEALS));
        SafeBalanceBreakdown b = run(s);
        // Histórico: 60,00 / 30 = 2,00/dia. Estimativa: 300,00 / 30 = 10,00/dia × 23 = 230,00.
        assertThat(item(b, TransactionCategory.MEALS).projected()).isEqualByComparingTo("230.00");
        assertThat(item(b, TransactionCategory.MEALS).basis()).isEqualTo(AverageBasis.ESTIMATE);
    }

    @Test
    void historyAboveEstimateKeepsHistory() {
        Scenario s = new Scenario();
        s.estimates.put(TransactionCategory.GROCERIES, new BigDecimal("300.00"));
        s.estimates.put(TransactionCategory.HEALTH, BigDecimal.ZERO); // zero informado nunca eleva a projeção
        s.txs.add(spend("2026-03-01", "900.00", TransactionCategory.GROCERIES));
        s.txs.add(spend("2026-03-02", "60.00", TransactionCategory.HEALTH));
        SafeBalanceBreakdown b = run(s);
        // Mercado: 900,00 / 30 = 30,00 × 23 = 690,00 > estimativa (10,00/dia). Saúde: 2,00 × 23 = 46,00.
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("690.00");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.HISTORY);
        assertThat(item(b, TransactionCategory.HEALTH).projected()).isEqualByComparingTo("46.00");
        assertThat(item(b, TransactionCategory.HEALTH).basis()).isEqualTo(AverageBasis.HISTORY);
    }

    @Test
    void partialHistoryAveragesOverAvailableDays() {
        Scenario s = new Scenario();
        s.historyStart = LocalDate.of(2026, 2, 20); // 20/02 a 10/03 = 19 dias
        s.txs.add(spend("2026-02-20", "180.00", TransactionCategory.GROCERIES));
        s.txs.add(spend("2026-03-09", "200.00", TransactionCategory.GROCERIES));
        SafeBalanceBreakdown b = run(s);
        // 380,00 / 19 = 20,00 × 23 = 460,00
        assertThat(item(b, TransactionCategory.GROCERIES).projected()).isEqualByComparingTo("460.00");
        assertThat(item(b, TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.PARTIAL_HISTORY);
        assertThat(codes(b)).containsExactly(WarningCode.PARTIAL_HISTORY);

        s.historyStart = LocalDate.of(2026, 2, 25); // 14 dias exatos → ainda PARTIAL_HISTORY
        assertThat(item(run(s), TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.PARTIAL_HISTORY);
        s.historyStart = LocalDate.of(2026, 2, 26); // 13 dias → estimativa
        assertThat(item(run(s), TransactionCategory.GROCERIES).basis()).isEqualTo(AverageBasis.NO_DATA);
    }

    @Test
    void billChargedOnCardIsNotDeductedTwice() {
        Scenario s = new Scenario();
        s.cards.add(CARD);
        s.bills.add(bill("Netflix", "55.90", 15, true, "NETFLIX"));
        s.txs.add(cardSpend("2026-02-15", "55.90", TransactionCategory.BILLS, "NETFLIX COM"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("0.00");
        assertThat(b.invoicesTotal()).isEqualByComparingTo("55.90");
    }

    // ---------- cartão sem dados recentes (mitigação do R-36 até a S7-07/S7-10) ----------

    @Test
    void cardWithoutRecentPurchasesDoesNotHideCardBills() {
        // Teste manual: cartão cadastrado sem nenhum lançamento e Netflix no cartão. A conta fixa sumia (C sem ela,
        // F = 0,00 por falta de dados). Na dúvida, ela entra como compromisso e o aviso explica.
        Scenario s = new Scenario();
        s.cards.add(CARD);
        s.bills.add(bill("Netflix", "39.90", 15, true, "NETFLIX"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("39.90");
        assertThat(b.bills()).singleElement().satisfies(p -> assertThat(p.name()).isEqualTo("Netflix"));
        assertThat(b.invoicesTotal()).isEqualByComparingTo("0.00");
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.CARD_WITHOUT_RECENT_DATA).singleElement()
                .satisfies(w -> assertThat(w.message()).contains("\"Cartão\"").contains("subestimad"));
    }

    @Test
    void cardBillWithoutAnyCardAccountIsStillACommitment() {
        Scenario s = new Scenario();
        s.bills.add(bill("Spotify", "21.90", 20, true, "SPOTIFY"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("21.90");
        assertThat(codes(b)).contains(WarningCode.CARD_BILL_WITHOUT_CARD).doesNotContain(WarningCode.CARD_WITHOUT_RECENT_DATA);
    }

    @Test
    void uncoveredCardBillIsNeverFlaggedOverdueNorSettledByCheckingOutflow() {
        // Revisão: paga no cartão, ela nunca terá saída na corrente; "vencida, pague antes de investir" seria falso,
        // e um débito parecido na corrente (outra conta com a mesma palavra-chave) não a quita.
        Scenario s = new Scenario(); // hoje 10/03, ciclo desde 05/03
        s.cards.add(CARD);
        s.bills.add(bill("Netflix", "39.90", 6, true, "NETFLIX"));
        s.txs.add(new Tx(CHECKING_ID, AccountType.CHECKING, LocalDate.of(2026, 3, 6), new BigDecimal("-39.90"),
                TransactionCategory.BILLS, "NETFLIX"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.bills()).singleElement().satisfies(p -> assertThat(p.overdue()).isFalse());
        assertThat(b.billsTotal()).isEqualByComparingTo("39.90");
        assertThat(codes(b)).doesNotContain(WarningCode.OVERDUE_BILL);
    }

    @Test
    void refundAloneIsNotCardData() {
        Scenario s = new Scenario();
        s.cards.add(CARD);
        s.bills.add(bill("Netflix", "39.90", 15, true, "NETFLIX"));
        s.txs.add(new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.of(2026, 3, 1), new BigDecimal("5.00"),
                TransactionCategory.SHOPPING, "ESTORNO LOJA"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("39.90");
        assertThat(codes(b)).contains(WarningCode.CARD_WITHOUT_RECENT_DATA);
    }

    @Test
    void onlyPurchasesInTheLast30DaysCountAsCardData() {
        Scenario s = new Scenario(); // hoje 10/03: janela [09/02, 10/03]
        s.cards.add(CARD);
        s.bills.add(bill("Netflix", "39.90", 15, true, "NETFLIX"));
        s.txs.add(cardSpend("2026-02-08", "100.00", TransactionCategory.SHOPPING, "LOJA")); // 31 dias: fora
        s.txs.add(new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.of(2026, 3, 1), new BigDecimal("100.00"),
                TransactionCategory.CREDIT_CARD_PAYMENT, "PAGAMENTO")); // pagamento não é compra
        assertThat(run(s).billsTotal()).isEqualByComparingTo("39.90");

        s.txs.add(cardSpend("2026-02-09", "10.00", TransactionCategory.SHOPPING, "LOJA")); // 30 dias: dentro
        SafeBalanceBreakdown covered = run(s);
        assertThat(codes(covered)).doesNotContain(WarningCode.CARD_WITHOUT_RECENT_DATA);
        // Expectativa alterada em 08/12/2026 (revisão Codex, achado 2): antes exigia C = 0,00, ou seja, uma compra
        // qualquer tirava a Netflix de C. Ter dados no cartão não prova que a Netflix está na fatura; ela só sai de C
        // com uma compra que a comprove.
        assertThat(covered.billsTotal()).isEqualByComparingTo("39.90");
        s.txs.add(cardSpend("2026-02-15", "39.90", TransactionCategory.BILLS, "NETFLIX COM"));
        assertThat(run(s).billsTotal()).isEqualByComparingTo("0.00");
    }

    @Test
    void anyCardWithoutDataKeepsCardBillsAsCommitments() {
        // Sem saber em qual cartão a conta é cobrada, um cartão sem dados basta para contá-la (pode contar em dobro
        // se ela estiver no outro cartão: erro para o lado seguro, e o aviso nomeia o cartão sem dados).
        Scenario s = new Scenario();
        UUID secondId = UUID.randomUUID();
        s.cards.add(CARD);
        s.cards.add(new CardAccount(secondId, "Cartão B", 1, 8));
        s.bills.add(bill("Netflix", "39.90", 15, true, "NETFLIX"));
        s.txs.add(cardSpend("2026-03-01", "50.00", TransactionCategory.SHOPPING, "LOJA"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("39.90");
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.CARD_WITHOUT_RECENT_DATA).singleElement()
                .satisfies(w -> assertThat(w.message()).contains("\"Cartão B\""));
    }

    // ---------- conta fixa no cartão só sai de C com compra que a comprove (revisão Codex, achado 2, R-36) ----------

    @Test
    void unrelatedCardPurchaseDoesNotRemoveCardBill() {
        // Par do revisor: R$ 1.000, margem zero, assinatura de R$ 100 no cartão (fechamento 3, vencimento 10).
        // A cobrança de 15/02 cai na fatura que vence em 10/03, dentro do ciclo [05/03, 02/04]. Sem compras: C = 100,
        // livre 900. Uma compra de R$ 1 sem relação com a assinatura não prova que ela está na fatura: C continua
        // 100 e F = 1 → livre 1000 − 100 − 1 = 899 (antes: C = 0, livre 999).
        Scenario s = new Scenario();
        s.balance = new BigDecimal("1000.00");
        s.floor = BigDecimal.ZERO;
        s.percent = BigDecimal.ZERO;
        s.cards.add(CARD);
        s.bills.add(bill("Assinatura", "100.00", 15, true, "ASSINATURA"));
        SafeBalanceBreakdown empty = run(s);
        assertThat(empty.billsTotal()).isEqualByComparingTo("100.00");
        assertThat(empty.safeToInvest()).isEqualByComparingTo("900.00");

        s.txs.add(cardSpend("2026-03-01", "1.00", TransactionCategory.SHOPPING, "LOJA"));
        SafeBalanceBreakdown partial = run(s);
        assertThat(partial.invoicesTotal()).isEqualByComparingTo("1.00");
        assertThat(partial.billsTotal()).isEqualByComparingTo("100.00");
        assertThat(partial.bills()).singleElement().satisfies(p -> {
            assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 3, 10)); // vencimento da fatura
            assertThat(p.overdue()).isFalse();
        });
        assertThat(partial.safeToInvest()).isEqualByComparingTo("899.00");
    }

    @Test
    void futureCardChargeInAnInvoiceDueBeforePaydayIsACommitment() {
        // Cartão com dados (fechamento 20, vencimento 1). A cobrança de 15/03 ainda não aconteceu (hoje 10/03), mas
        // cai na fatura que fecha em 20/03 e vence em 01/04, antes do salário de 02/04: é compromisso do ciclo.
        Scenario s = new Scenario();
        s.cards.add(new CardAccount(CARD_ID, "Cartão", 20, 1));
        s.bills.add(bill("Streaming", "50.00", 15, true, "STREAMING"));
        s.txs.add(cardSpend("2026-03-01", "30.00", TransactionCategory.SHOPPING, "LOJA"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("50.00");
        assertThat(b.bills()).singleElement().satisfies(p ->
                assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 4, 1)));
    }

    @Test
    void cardChargeWhoseInvoiceIsOutsideTheCycleIsNotACommitment() {
        // Fechamento 28, vencimento 4: a cobrança de 15/02 vai para a fatura que vence em 04/03 (antes do ciclo) e a
        // de 15/03 para a que vence em 04/04 (depois do salário de 02/04). Nenhuma pesa neste ciclo, como em F.
        Scenario s = new Scenario();
        s.cards.add(new CardAccount(CARD_ID, "Cartão", 28, 4));
        s.bills.add(bill("Streaming", "50.00", 15, true, "STREAMING"));
        assertThat(run(s).billsTotal()).isEqualByComparingTo("0.00");
    }

    @Test
    void purchaseInAnotherInvoiceDoesNotProveTheChargeInThisCycle() {
        // Revisão (reviewer, bloqueador 1): salário dia 10, ciclo [10/03, 10/04], hoje 06/04. Cartão fecha 25, vence 5.
        // A cobrança de 02/03 cai na fatura de 05/04 (no ciclo). A compra "ASSINATURA" de 02/04 é a cobrança de abril,
        // que vai para a fatura de 05/05: não prova nada sobre a de 05/04. C continua 100 → livre 1000 − 100 = 900.
        Scenario s = new Scenario();
        s.today = LocalDate.of(2026, 4, 6);
        s.payday = 10;
        s.balance = new BigDecimal("1000.00");
        s.floor = BigDecimal.ZERO;
        s.percent = BigDecimal.ZERO;
        s.cards.add(new CardAccount(CARD_ID, "Cartão", 25, 5));
        s.bills.add(bill("Assinatura", "100.00", 2, true, "ASSINATURA"));
        s.txs.add(cardSpend("2026-04-02", "100.00", TransactionCategory.BILLS, "ASSINATURA"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.invoicesTotal()).isEqualByComparingTo("0.00");
        assertThat(b.billsTotal()).isEqualByComparingTo("100.00");
        assertThat(b.safeToInvest()).isEqualByComparingTo("900.00");

        s.txs.add(cardSpend("2026-03-02", "100.00", TransactionCategory.BILLS, "ASSINATURA")); // a da fatura de 05/04
        SafeBalanceBreakdown proven = run(s);
        assertThat(proven.billsTotal()).isEqualByComparingTo("0.00");
        assertThat(proven.invoicesTotal()).isEqualByComparingTo("100.00");
        assertThat(proven.safeToInvest()).isEqualByComparingTo("900.00");
    }

    @Test
    void cardWarningMentionsCardBillsOnlyWhenTheyAreInC() {
        // Sem dados no cartão, mas a cobrança cai fora do ciclo (fechamento 28, vencimento 4): o aviso não pode dizer
        // que as contas no cartão entram como compromisso.
        Scenario s = new Scenario();
        s.cards.add(new CardAccount(CARD_ID, "Cartão", 28, 4));
        s.bills.add(bill("Streaming", "50.00", 15, true, "STREAMING"));
        SafeBalanceBreakdown b = run(s);
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.CARD_WITHOUT_RECENT_DATA).singleElement()
                .satisfies(w -> assertThat(w.message()).doesNotContain("compromisso"));
    }

    @Test
    void invoiceDueAfterPaydayIsNotDeducted() {
        Scenario s = new Scenario();
        s.cards.add(CARD);
        s.txs.add(cardSpend("2026-03-05", "2000.00", TransactionCategory.SHOPPING, "TV")); // fatura de abril, vence 10/04
        SafeBalanceBreakdown b = run(s);
        assertThat(b.invoicesTotal()).isEqualByComparingTo("0.00");
    }

    @Test
    void overdueItemsAreDeductedAndWarned() {
        Scenario s = fullScenario();
        s.today = LocalDate.of(2026, 3, 21); // Luz (20/03) e fatura (10/03) vencidas e não pagas
        SafeBalanceBreakdown b = run(s);
        assertThat(b.billsTotal()).isEqualByComparingTo("150.00");
        assertThat(b.invoicesTotal()).isEqualByComparingTo("800.00");
        assertThat(codes(b)).contains(WarningCode.OVERDUE_BILL, WarningCode.OVERDUE_INVOICE);
    }

    @Test
    void staleBalanceAndMissingCheckingAreWarned() {
        Scenario s = new Scenario();
        s.balanceAsOf = LocalDate.of(2026, 3, 6); // 4 dias antes de hoje
        assertThat(codes(run(s))).contains(WarningCode.STALE_BALANCE);
        s.balanceAsOf = LocalDate.of(2026, 3, 7); // 3 dias → ainda aceitável
        assertThat(codes(run(s))).doesNotContain(WarningCode.STALE_BALANCE);

        s.hasChecking = false;
        SafeBalanceBreakdown b = run(s);
        assertThat(b.availableBalance()).isEqualByComparingTo("0.00");
        assertThat(codes(b)).contains(WarningCode.NO_CHECKING_ACCOUNT);
    }

    @Test
    void twoCardsOnlyTheOneDueBeforePaydayCounts() {
        Scenario s = new Scenario();
        UUID secondId = UUID.randomUUID();
        // Cartão A: fecha 03, vence 10 → fatura de março (vence 10/03) entra.
        // Cartão B: fecha 01, vence 08 → fatura de abril (vence 08/04) fica depois do salário de 02/04 e não entra.
        s.cards.add(CARD);
        s.cards.add(new CardAccount(secondId, "Cartão B", 1, 8));
        s.txs.add(cardSpend("2026-02-20", "400.00", TransactionCategory.SHOPPING, "LOJA A"));
        s.txs.add(new Tx(secondId, AccountType.CREDIT_CARD, LocalDate.of(2026, 3, 5), new BigDecimal("-700.00"),
                TransactionCategory.SHOPPING, "LOJA B"));
        SafeBalanceBreakdown b = run(s);

        assertThat(b.invoices()).singleElement().satisfies(i -> {
            assertThat(i.cardName()).isEqualTo("Cartão");
            assertThat(i.dueDate()).isEqualTo(LocalDate.of(2026, 3, 10));
        });
        assertThat(b.invoicesTotal()).isEqualByComparingTo("400.00");

        // Com salário no dia 10 (ciclo 10/03 → 10/04), a fatura de B (vence 08/04) também entra. A fatura de A
        // (vence 10/03 = início do ciclo) continua no ciclo, não paga em 11/03 → vencida, conta e gera aviso.
        s.payday = 10;
        s.today = LocalDate.of(2026, 3, 11);
        SafeBalanceBreakdown later = run(s);
        assertThat(later.invoices()).extracting(CardInvoiceCalculator.CardInvoice::cardName)
                .containsExactly("Cartão", "Cartão B");
        assertThat(later.invoices().get(0).overdue()).isTrue();
        assertThat(later.invoices().get(1).open()).isTrue();
        assertThat(later.invoicesTotal()).isEqualByComparingTo("1100.00");
        assertThat(codes(later)).contains(WarningCode.OVERDUE_INVOICE, WarningCode.OPEN_INVOICE);
    }

    @Test
    void negativeBalanceShowsRealDeductionsAndFullDeficit() {
        Scenario s = fullScenario();
        s.balance = new BigDecimal("-200.00"); // cheque especial
        SafeBalanceBreakdown b = run(s);

        // As deduções continuam visíveis com o valor real; só o resultado é limitado a zero.
        assertThat(b.availableBalance()).isEqualByComparingTo("-200.00");
        assertThat(b.totalCommitments()).isEqualByComparingTo("2234.10");
        assertThat(b.safeToInvest()).isEqualByComparingTo("0.00");
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.COMMITMENTS_EXCEED_BALANCE)
                .singleElement()
                .satisfies(w -> assertThat(w.amount()).isEqualByComparingTo("2434.10")); // 2234,10 + 200,00
    }

    @Test
    void openInvoiceIsWarnedClosedIsNot() {
        Scenario s = new Scenario();
        s.cards.add(CARD);
        s.payday = 15;                         // salário 15/04 (quarta)
        s.today = LocalDate.of(2026, 3, 20);
        s.txs.add(cardSpend("2026-03-01", "250.00", TransactionCategory.SHOPPING, "LOJA")); // fatura de março, paga
        s.txs.add(new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.of(2026, 3, 9), new BigDecimal("250.00"),
                TransactionCategory.CREDIT_CARD_PAYMENT, "PAGAMENTO RECEBIDO"));
        s.txs.add(cardSpend("2026-03-12", "180.00", TransactionCategory.SHOPPING, "LOJA")); // fatura de abril, aberta
        SafeBalanceBreakdown b = run(s);

        assertThat(b.invoices()).singleElement().satisfies(i -> {
            assertThat(i.open()).isTrue();
            assertThat(i.dueDate()).isEqualTo(LocalDate.of(2026, 4, 10));
        });
        assertThat(b.warnings()).filteredOn(w -> w.code() == WarningCode.OPEN_INVOICE).singleElement()
                .satisfies(w -> {
                    assertThat(w.amount()).isEqualByComparingTo("180.00");
                    assertThat(w.message()).contains("ainda está aberta").contains("10/04/2026");
                });

        // Fatura já fechada (cenário completo, fechou em 03/03): sem aviso de fatura aberta.
        assertThat(codes(run(fullScenario()))).doesNotContain(WarningCode.OPEN_INVOICE);
    }

    @Test
    void validatesInput() {
        Scenario s = new Scenario();
        s.payday = 0;
        assertThatThrownBy(s::build).isInstanceOf(IllegalArgumentException.class);
        s.payday = 5;
        s.percent = new BigDecimal("1.01");
        assertThatThrownBy(s::build).isInstanceOf(IllegalArgumentException.class);
        s.percent = new BigDecimal("0.10");
        s.floor = new BigDecimal("-1");
        assertThatThrownBy(s::build).isInstanceOf(IllegalArgumentException.class);
    }
}
