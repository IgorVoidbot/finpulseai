package com.finpulse.engine.cashflow;

import static com.finpulse.transaction.TransactionCategory.CREDIT_CARD_PAYMENT;
import static com.finpulse.transaction.TransactionCategory.GROCERIES;
import static com.finpulse.transaction.TransactionCategory.SHOPPING;
import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.BillReconciler.PendingBill;
import com.finpulse.engine.cashflow.CardInvoiceCalculator.CardInvoice;
import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.CheckingAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.AverageBasis;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Warning;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.shared.time.BankingCalendar;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * S7-01, bordas da matriz com dados fictícios e datas civis de São Paulo:
 * M-12, lançamento isolado de outra conta, dois extratos de um dia separados por lacuna e manuais esparsos;
 * M-13, virada de ciclo e ano, alteração do valor e vencimento, fatura parcial e dívida além de 150 dias;
 * M-14, média periódica projetada pelo mesmo número de dias;
 * M-15, essencial sem estimativa versus estimativa zero explícita com saldo positivo.
 */
class CycleIntegrityTest {

    private static final UUID CHECKING = new UUID(0, 1);
    private static final CardAccount CARD = new CardAccount(new UUID(0, 2), "Cartão", 10, 20);
    private static final UUID BILL = new UUID(0, 3);
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 6);
    private static final LocalDate JANUARY_PAYDAY = LocalDate.of(2026, 1, 6);
    private static final LocalDate DECEMBER_PAYDAY = LocalDate.of(2025, 12, 5);
    private static final LocalDate FEBRUARY_PAYDAY = LocalDate.of(2026, 2, 6);

    private static SafeBalanceBreakdown essentials(List<Tx> transactions, Map<TransactionCategory, BigDecimal> estimates) {
        var checking = new CheckingAccount(CHECKING, "Corrente", new BigDecimal("500.00"), TODAY);
        LocalDate earliest = transactions.stream().map(Tx::date).min(LocalDate::compareTo).orElse(null);
        return new SafeToInvestEngine().calculate(new SafeToInvestInput(TODAY, 6, List.of(checking),
                List.of(), List.of(), transactions, earliest, estimates, Set.of(GROCERIES),
                BigDecimal.ZERO, BigDecimal.ZERO));
    }

    private static Tx grocery(int daysAgo, String amount) {
        return new Tx(CHECKING, AccountType.CHECKING, TODAY.minusDays(daysAgo), new BigDecimal(amount),
                GROCERIES, "mercado");
    }

    private static Tx cardTx(LocalDate date, String amount, TransactionCategory category) {
        return new Tx(CARD.id(), AccountType.CREDIT_CARD, date, new BigDecimal(amount), category, "cartao");
    }

    // Fonte e intervalo do extrato não existem em Tx. Só os movimentos chegam ao motor.
    static Stream<Arguments> unprovenCoverage() {
        return Stream.of(
                Arguments.of("lançamento isolado no cartão há 60 dias",
                        List.of(cardTx(TODAY.minusDays(60), "-45.00", SHOPPING)), "0.00", "500.00"),
                Arguments.of("extratos apenas do primeiro e do último dia",
                        List.of(grocery(29, "-30.00"), grocery(0, "-30.00")), "60.00", "440.00"),
                Arguments.of("três lançamentos manuais em 46 dias",
                        List.of(grocery(45, "-15.00"), grocery(20, "-15.00"), grocery(3, "-15.00")),
                        "30.00", "470.00"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unprovenCoverage")
    void m12CurrentlyTreatsElapsedDaysAsFullCoverage(String scenario, List<Tx> transactions,
            String projected, String safe) {
        var result = essentials(transactions, Map.of());
        assertThat(result.essentials()).singleElement().satisfies(item ->
                assertThat(item.basis()).isEqualTo(AverageBasis.HISTORY));
        assertThat(result.essentialTotal()).isEqualByComparingTo(projected);
        assertThat(result.safeToInvest()).isEqualByComparingTo(safe);
    }

    // Revisão do Codex (08/12/2026, achado 6): exigir só "basis != HISTORY" aceitaria trocar o rótulo e manter os
    // 500, 440 e 470 livres. Sem cobertura comprovada e sem estimativa, os essenciais são desconhecidos: o valor
    // sai indeterminado (null + motivo, PRD §12.2), como no M-15. Dois vermelhos, um por tarefa: a S7-05 troca a
    // base (e define o código de motivo de cobertura, que este teste passa a exigir); a S7-10, o valor.
    @Disabled("R-04/R-38: reproduz cobertura presumida sem estimativa; habilitar na S7-05")
    @ParameterizedTest(name = "{0}")
    @MethodSource("unprovenCoverage")
    void m12CannotClaimFullHistoryWithoutProvenCoverage(String scenario, List<Tx> transactions,
            String projected, String safe) {
        var result = essentials(transactions, Map.of());
        assertThat(result.essentials()).singleElement().satisfies(item ->
                assertThat(item.basis()).isNotEqualTo(AverageBasis.HISTORY));
    }

    @Disabled("R-04/R-38: reproduz valor presumido com cobertura não comprovada; habilitar na S7-10")
    @ParameterizedTest(name = "{0}")
    @MethodSource("unprovenCoverage")
    void m12UnprovenCoverageRequiresIndeterminateAmount(String scenario, List<Tx> transactions,
            String projected, String safe) {
        var result = essentials(transactions, Map.of());
        assertThat(result.safeToInvest()).as("valor presumido com cobertura não comprovada: " + safe).isNull();
    }

    private static List<PendingBill> billsAtRollover() {
        // A conta começou em dezembro. Só a definição vigente chega ao motor a cada cálculo.
        var original = new BillDefinition(BILL, "Internet", new BigDecimal("100.00"), 20, false, "internet");
        var reconciler = new BillReconciler();
        var before = reconciler.pending(List.of(original), List.of(), DECEMBER_PAYDAY, JANUARY_PAYDAY,
                JANUARY_PAYDAY.minusDays(1));
        assertThat(before).singleElement().satisfies(bill -> {
            assertThat(bill.dueDate()).isEqualTo(LocalDate.of(2025, 12, 20));
            assertThat(bill.amount()).isEqualByComparingTo("100.00");
            assertThat(bill.overdue()).isTrue();
        });

        var edited = new BillDefinition(BILL, "Internet", new BigDecimal("130.00"), 22, false, "internet");
        return reconciler.pending(List.of(edited), List.of(), JANUARY_PAYDAY, FEBRUARY_PAYDAY, JANUARY_PAYDAY);
    }

    @Test
    void m13CurrentlyKeepsOnlyNewBillTermsAfterRollover() {
        assertThat(billsAtRollover()).singleElement().satisfies(bill -> {
            assertThat(bill.dueDate()).isEqualTo(LocalDate.of(2026, 1, 22));
            assertThat(bill.amount()).isEqualByComparingTo("130.00");
        });
    }

    @Test
    @Disabled("R-07: reproduz perda da ocorrência vencida após edição e virada; habilitar na S7-07")
    void m13UnpaidBillRetainsOriginalDueDateAndAmountAfterEdit() {
        var pending = billsAtRollover();
        assertThat(pending).extracting(PendingBill::dueDate)
                .containsExactly(LocalDate.of(2025, 12, 20), LocalDate.of(2026, 1, 22));
        assertThat(pending.getFirst().amount()).isEqualByComparingTo("100.00");
        assertThat(pending.getFirst().overdue()).isTrue();
        assertThat(pending.getLast().amount()).isEqualByComparingTo("130.00");
    }

    static Stream<Arguments> unpaidInvoices() {
        // Na consulta de janeiro, o vencimento de julho já passou há mais de 150 dias.
        return Stream.of(
                Arguments.of(LocalDate.of(2025, 12, 20), "40.00", "60.00"),
                Arguments.of(LocalDate.of(2025, 7, 20), "0.00", "100.00"));
    }

    private static List<CardInvoice> invoicesAtRollover(LocalDate due, String paid, String remaining) {
        var transactions = new ArrayList<Tx>();
        transactions.add(cardTx(due.minusDays(15), "-100.00", SHOPPING));
        if (new BigDecimal(paid).signum() > 0) {
            transactions.add(cardTx(due, paid, CREDIT_CARD_PAYMENT));
        }
        var calculator = new CardInvoiceCalculator();
        // No ciclo original, a mesma compra produz a fatura e a quitação esperadas.
        var calendar = new BankingCalendar();
        LocalDate dayAfterDue = due.plusDays(1);
        var original = calculator.invoicesInCycle(List.of(CARD), transactions, calendar.previousPayday(dayAfterDue, 6),
                calendar.nextPayday(dayAfterDue, 6), dayAfterDue);
        assertThat(original).singleElement().satisfies(invoice -> {
            assertThat(invoice.dueDate()).isEqualTo(due);
            assertThat(invoice.paid()).isEqualByComparingTo(paid);
            assertThat(invoice.pending()).isEqualByComparingTo(remaining);
            assertThat(invoice.overdue()).isTrue();
        });
        // Até a compra de julho é entregue: isola o motor da truncagem adicional na consulta do serviço.
        return calculator.invoicesInCycle(List.of(CARD), transactions, JANUARY_PAYDAY, FEBRUARY_PAYDAY, JANUARY_PAYDAY);
    }

    @ParameterizedTest
    @MethodSource("unpaidInvoices")
    void m13CurrentlyDropsOutstandingInvoices(LocalDate due, String paid, String remaining) {
        assertThat(invoicesAtRollover(due, paid, remaining)).isEmpty();
    }

    @Disabled("R-07: reproduz perda do saldo pendente de fatura antiga; habilitar na S7-07")
    @ParameterizedTest
    @MethodSource("unpaidInvoices")
    void m13OutstandingInvoiceSurvivesRollover(LocalDate due, String paid, String remaining) {
        assertThat(invoicesAtRollover(due, paid, remaining)).singleElement().satisfies(invoice -> {
            assertThat(invoice.dueDate()).isEqualTo(due);
            assertThat(invoice.total()).isEqualByComparingTo("100.00");
            assertThat(invoice.paid()).isEqualByComparingTo(paid);
            assertThat(invoice.pending()).isEqualByComparingTo(remaining);
            assertThat(invoice.overdue()).isTrue();
        });
    }

    private static SafeBalanceBreakdown thirtyDayProjection() {
        // 29 × 3,33 + 3,43 = 100,00. Há um movimento em cada dia da janela.
        var transactions = new ArrayList<Tx>();
        for (int daysAgo = 29; daysAgo > 0; daysAgo--) {
            transactions.add(grocery(daysAgo, "-3.33"));
        }
        transactions.add(grocery(0, "-3.43"));
        var result = essentials(transactions, Map.of());
        assertThat(result.daysRemaining()).isEqualTo(30);
        return result;
    }

    // A caracterização do comportamento anterior (média 3,33 × 30 = 99,90, livre 400,10) saiu da suíte com a D-07
    // (09/12/2026, achado 7 do Codex); o resultado observado fica na MATRIX.md (M-14) e no EVIDENCIA.txt.
    @Test
    void m14EqualLengthProjectionPreservesTotalSpent() {
        var result = thirtyDayProjection();
        assertThat(result.essentials()).singleElement().satisfies(item -> {
            assertThat(item.dailyAverage()).as("informativa").isEqualByComparingTo("3.33");
            assertThat(item.baseAmount()).isEqualByComparingTo("100.00");
            assertThat(item.baseDays()).isEqualTo(30);
        });
        assertThat(result.essentialTotal()).isEqualByComparingTo("100.00");
        assertThat(result.safeToInvest()).isEqualByComparingTo("400.00");
    }

    @Test
    void m15CurrentlyWarnsButReleasesFullBalanceForUnknownEssentials() {
        var result = essentials(List.of(), Map.of());
        assertThat(result.essentials()).singleElement().satisfies(item ->
                assertThat(item.basis()).isEqualTo(AverageBasis.NO_DATA));
        assertThat(result.warnings()).extracting(Warning::code).contains(WarningCode.MISSING_ESTIMATE);
        assertThat(result.essentialTotal()).isEqualByComparingTo("0.00");
        assertThat(result.safeToInvest()).isEqualByComparingTo("500.00");
    }

    @Test
    void m15ExplicitZeroEstimateIsKnown() {
        var result = essentials(List.of(), Map.of(GROCERIES, BigDecimal.ZERO));
        assertThat(result.essentials()).singleElement().satisfies(item ->
                assertThat(item.basis()).isEqualTo(AverageBasis.ESTIMATE));
        assertThat(result.warnings()).extracting(Warning::code).doesNotContain(WarningCode.MISSING_ESTIMATE);
        assertThat(result.safeToInvest()).isEqualByComparingTo("500.00");
    }

    @Test
    @Disabled("R-36: reproduz saldo acionável com essenciais desconhecidos; habilitar na S7-10")
    void m15UnknownEssentialsRequireIndeterminateAmount() {
        var result = essentials(List.of(), Map.of());
        assertThat(result.warnings()).extracting(Warning::code).contains(WarningCode.MISSING_ESTIMATE);
        assertThat(result.safeToInvest()).isNull();
    }
}
