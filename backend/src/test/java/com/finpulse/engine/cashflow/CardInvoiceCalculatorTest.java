package com.finpulse.engine.cashflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CardInvoiceCalculator.CardInvoice;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/*
 * Bordas: fatura fechada não paga; fatura aberta que vence antes do salário; fatura que vence depois do salário
 * (não entra); compra no dia do fechamento (vai para a próxima); estorno reduz; pagamento parcial e total;
 * pagamento pelo lado da conta corrente (cartão único) sem contar em dobro; pagamento da fatura anterior ao
 * ciclo não abate a atual; vencido e não pago → overdue; vencimento no mês seguinte (dueDay ≤ closingDay);
 * fechamento dia 31 em fevereiro; virada de ano; total com crédito (≤ 0) é ignorado.
 */
class CardInvoiceCalculatorTest {

    private final CardInvoiceCalculator calc = new CardInvoiceCalculator();
    private static final UUID CARD_ID = UUID.randomUUID();
    private static final UUID CHECKING_ID = UUID.randomUUID();
    // Fecha dia 3, vence dia 10 (mesmo mês).
    private static final CardAccount CARD = new CardAccount(CARD_ID, "Cartão", 3, 10);

    private static Tx purchase(String date, String amount) {
        return new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.parse(date), new BigDecimal(amount).negate(),
                TransactionCategory.SHOPPING, "COMPRA");
    }

    private static Tx cardPayment(String date, String amount) {
        return new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.parse(date), new BigDecimal(amount),
                TransactionCategory.CREDIT_CARD_PAYMENT, "PAGAMENTO RECEBIDO");
    }

    private static Tx checkingPayment(String date, String amount) {
        return new Tx(CHECKING_ID, AccountType.CHECKING, LocalDate.parse(date), new BigDecimal(amount).negate(),
                TransactionCategory.CREDIT_CARD_PAYMENT, "PAGAMENTO FATURA");
    }

    private List<CardInvoice> run(List<Tx> txs, String cycleStart, String nextPayday, String today) {
        return calc.invoicesInCycle(List.of(CARD), txs, LocalDate.parse(cycleStart), LocalDate.parse(nextPayday),
                LocalDate.parse(today));
    }

    @Test
    void closedUnpaidInvoiceDueBeforePaydayCounts() {
        // Ciclo 05/03 → 02/04, hoje 06/03. Fatura de março: compras de [03/02, 03/03), vence 10/03.
        var txs = List.of(purchase("2026-02-10", "300.00"), purchase("2026-03-01", "200.50"));
        var invoices = run(txs, "2026-03-05", "2026-04-02", "2026-03-06");

        assertThat(invoices).singleElement().satisfies(i -> {
            assertThat(i.closingDate()).isEqualTo(LocalDate.of(2026, 3, 3));
            assertThat(i.dueDate()).isEqualTo(LocalDate.of(2026, 3, 10));
            assertThat(i.total()).isEqualByComparingTo("500.50");
            assertThat(i.pending()).isEqualByComparingTo("500.50");
            assertThat(i.open()).isFalse();
            assertThat(i.overdue()).isFalse();
        });
    }

    @Test
    void invoiceDueAfterPaydayIsNotCounted() {
        // Fatura de abril (fecha 03/04, vence 10/04) vence depois do salário de 02/04 → fora.
        var txs = List.of(purchase("2026-03-15", "999.00"));
        assertThat(run(txs, "2026-03-05", "2026-04-02", "2026-03-20")).isEmpty();
    }

    @Test
    void openInvoiceDueBeforePaydayCountsAndIsMarkedOpen() {
        // Salário dia 15/04: a fatura de abril (vence 10/04) está aberta em 20/03 e já pesa.
        var txs = List.of(purchase("2026-03-15", "120.00"));
        var invoices = run(txs, "2026-03-13", "2026-04-15", "2026-03-20");
        assertThat(invoices).singleElement().satisfies(i -> {
            assertThat(i.dueDate()).isEqualTo(LocalDate.of(2026, 4, 10));
            assertThat(i.open()).isTrue();
            assertThat(i.pending()).isEqualByComparingTo("120.00");
        });
    }

    @Test
    void purchaseOnClosingDayGoesToNextInvoiceAndRefundsReduce() {
        var refund = new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.of(2026, 2, 20), new BigDecimal("50.00"),
                TransactionCategory.SHOPPING, "ESTORNO");
        var txs = List.of(purchase("2026-02-15", "200.00"), refund, purchase("2026-03-03", "80.00"));
        var invoices = run(txs, "2026-03-05", "2026-04-02", "2026-03-06");
        assertThat(invoices).singleElement()
                .satisfies(i -> assertThat(i.total()).isEqualByComparingTo("150.00")); // 80,00 vai para abril
    }

    @Test
    void partialAndFullPaymentsOnCardSide() {
        var base = List.of(purchase("2026-02-15", "500.00"));
        var partial = new ArrayList<>(base);
        partial.add(cardPayment("2026-03-08", "200.00"));
        assertThat(run(partial, "2026-03-05", "2026-04-02", "2026-03-09")).singleElement().satisfies(i -> {
            assertThat(i.paid()).isEqualByComparingTo("200.00");
            assertThat(i.pending()).isEqualByComparingTo("300.00");
        });

        var full = new ArrayList<>(base);
        full.add(cardPayment("2026-03-09", "500.00"));
        assertThat(run(full, "2026-03-05", "2026-04-02", "2026-03-09")).isEmpty();
    }

    @Test
    void checkingSidePaymentUsedOnlyWhenCardHasNoneAndNeverDoubleCounted() {
        var txs = new ArrayList<>(List.of(purchase("2026-02-15", "500.00"), checkingPayment("2026-03-09", "500.00")));
        assertThat(run(txs, "2026-03-05", "2026-04-02", "2026-03-10")).isEmpty();

        // Mesmo pagamento registrado nos dois lados: conta só uma vez (lado do cartão).
        txs.add(cardPayment("2026-03-09", "500.00"));
        txs.add(purchase("2026-03-04", "100.00")); // fatura de abril, fora do ciclo — não deve receber sobra
        assertThat(run(txs, "2026-03-05", "2026-04-02", "2026-03-10")).isEmpty();
        assertThat(run(txs, "2026-03-05", "2026-04-15", "2026-03-10")).singleElement()
                .satisfies(i -> assertThat(i.pending()).isEqualByComparingTo("100.00"));
    }

    @Test
    void checkingSideIgnoredWithMultipleCards() {
        var other = new CardAccount(UUID.randomUUID(), "Outro", 3, 10);
        var txs = List.of(purchase("2026-02-15", "500.00"), checkingPayment("2026-03-09", "500.00"));
        var invoices = calc.invoicesInCycle(List.of(CARD, other), txs, LocalDate.of(2026, 3, 5),
                LocalDate.of(2026, 4, 2), LocalDate.of(2026, 3, 10));
        assertThat(invoices).singleElement().satisfies(i -> assertThat(i.pending()).isEqualByComparingTo("500.00"));
    }

    @Test
    void paymentOfPreviousInvoiceDoesNotReduceCurrentOne() {
        // Fatura de fevereiro (compras de janeiro, vence 10/02) paga em 12/02, antes do ciclo começar (05/03)...
        // ...mas aqui o pagamento ocorre em 06/03 (atrasado): deve abater fevereiro, não março.
        var txs = List.of(purchase("2026-01-10", "400.00"), purchase("2026-02-15", "250.00"),
                cardPayment("2026-03-06", "400.00"));
        assertThat(run(txs, "2026-03-05", "2026-04-02", "2026-03-07")).singleElement()
                .satisfies(i -> {
                    assertThat(i.dueDate()).isEqualTo(LocalDate.of(2026, 3, 10));
                    assertThat(i.pending()).isEqualByComparingTo("250.00");
                });
    }

    @Test
    void overdueInvoiceInCycleIsFlagged() {
        var txs = List.of(purchase("2026-02-15", "250.00"));
        assertThat(run(txs, "2026-03-05", "2026-04-02", "2026-03-15")).singleElement()
                .satisfies(i -> assertThat(i.overdue()).isTrue());
    }

    @Test
    void dueNextMonthWhenDueDayNotAfterClosingDay() {
        // Fecha dia 25, vence dia 5 do mês seguinte.
        var card = new CardAccount(CARD_ID, "Cartão", 25, 5);
        var txs = List.of(purchase("2026-03-10", "100.00"));
        var invoices = calc.invoicesInCycle(List.of(card), txs, LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30), LocalDate.of(2026, 3, 31));
        assertThat(invoices).singleElement().satisfies(i -> {
            assertThat(i.closingDate()).isEqualTo(LocalDate.of(2026, 3, 25));
            assertThat(i.dueDate()).isEqualTo(LocalDate.of(2026, 4, 5));
        });
    }

    @Test
    void closingDay31InFebruaryAndYearBoundary() {
        var card = new CardAccount(CARD_ID, "Cartão", 31, 7);
        // Fatura de fevereiro/2027 fecha 28/02, contém [31/01, 28/02), vence 07/03.
        var txs = List.of(purchase("2027-02-27", "90.00"), purchase("2027-02-28", "10.00"));
        var invoices = calc.invoicesInCycle(List.of(card), txs, LocalDate.of(2027, 3, 5),
                LocalDate.of(2027, 4, 5), LocalDate.of(2027, 3, 5));
        assertThat(invoices).singleElement().satisfies(i -> {
            assertThat(i.closingDate()).isEqualTo(LocalDate.of(2027, 2, 28));
            assertThat(i.total()).isEqualByComparingTo("90.00");
        });

        // Dezembro → janeiro: fatura fecha 31/12/2026, vence 07/01/2027.
        var dec = calc.invoicesInCycle(List.of(card), List.of(purchase("2026-12-20", "70.00")),
                LocalDate.of(2027, 1, 5), LocalDate.of(2027, 2, 5), LocalDate.of(2027, 1, 5));
        assertThat(dec).singleElement().satisfies(i -> assertThat(i.dueDate()).isEqualTo(LocalDate.of(2027, 1, 7)));
    }

    @Test
    void creditBalanceInvoiceIsIgnored() {
        var refund = new Tx(CARD_ID, AccountType.CREDIT_CARD, LocalDate.of(2026, 2, 20), new BigDecimal("50.00"),
                TransactionCategory.SHOPPING, "ESTORNO");
        assertThat(run(List.of(refund), "2026-03-05", "2026-04-02", "2026-03-06")).isEmpty();
    }

    @Test
    void invoiceDueForFollowsTheClosingWindow() {
        var sameMonth = new CardAccount(UUID.randomUUID(), "A", 3, 10);   // vence no mês do fechamento
        assertThat(CardInvoiceCalculator.invoiceDueFor(sameMonth, LocalDate.of(2026, 3, 2))).isEqualTo(LocalDate.of(2026, 3, 10));
        // Compra no dia do fechamento vai para a fatura seguinte.
        assertThat(CardInvoiceCalculator.invoiceDueFor(sameMonth, LocalDate.of(2026, 3, 3))).isEqualTo(LocalDate.of(2026, 4, 10));
        var nextMonth = new CardAccount(UUID.randomUUID(), "B", 25, 5);   // vence no mês seguinte ao fechamento
        assertThat(CardInvoiceCalculator.invoiceDueFor(nextMonth, LocalDate.of(2026, 12, 24))).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(CardInvoiceCalculator.invoiceDueFor(nextMonth, LocalDate.of(2026, 12, 25))).isEqualTo(LocalDate.of(2027, 2, 5));
        // Fechamento 31 em fevereiro de 2028 (bissexto) → 29/02; compra em 29/02 vai para a fatura que fecha em 31/03.
        var day31 = new CardAccount(UUID.randomUUID(), "C", 31, 10);
        assertThat(CardInvoiceCalculator.invoiceDueFor(day31, LocalDate.of(2028, 2, 28))).isEqualTo(LocalDate.of(2028, 3, 10));
        assertThat(CardInvoiceCalculator.invoiceDueFor(day31, LocalDate.of(2028, 2, 29))).isEqualTo(LocalDate.of(2028, 4, 10));
    }
}
