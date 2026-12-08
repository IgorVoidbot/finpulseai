package com.finpulse.engine.cashflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/*
 * Bordas: conta paga dentro de ±5% (limites exatos); fora da tolerância; descrição sem a palavra-chave;
 * pagamento antes da janela de 20 dias; pagamento no cartão não quita; conta no cartão ignorada;
 * vencida e não paga → overdue; vencimento no dia do salário (inclusivo); dia 31 em mês curto;
 * ciclo atravessando o ano; uma transação não quita duas ocorrências; sem palavra-chave → usa o nome.
 */
class BillReconcilerTest {

    private static final UUID CHECKING = UUID.randomUUID();
    private static final UUID CARD = UUID.randomUUID();
    private final BillReconciler reconciler = new BillReconciler();

    private static BillDefinition bill(String name, String amount, int dueDay, String keyword) {
        return new BillDefinition(UUID.randomUUID(), name, new BigDecimal(amount), dueDay, false, keyword);
    }

    private static Tx paid(String date, String amount, String description) {
        return new Tx(CHECKING, AccountType.CHECKING, LocalDate.parse(date), new BigDecimal(amount).negate(),
                TransactionCategory.BILLS, description);
    }

    private static final LocalDate CYCLE_START = LocalDate.of(2026, 3, 5);
    private static final LocalDate NEXT_PAYDAY = LocalDate.of(2026, 4, 2);

    @Test
    void unpaidBillDueBeforePaydayIsPending() {
        var b = bill("Luz", "150.00", 20, "ENEL");
        var pending = reconciler.pending(List.of(b), List.of(), CYCLE_START, NEXT_PAYDAY, LocalDate.of(2026, 3, 10));
        assertThat(pending).singleElement().satisfies(p -> {
            assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 3, 20));
            assertThat(p.amount()).isEqualByComparingTo("150.00");
            assertThat(p.overdue()).isFalse();
        });
    }

    @Test
    void paymentWithinToleranceReconciles() {
        var b = bill("Luz", "100.00", 20, "ENEL");
        LocalDate today = LocalDate.of(2026, 3, 21);
        // 105,00 = exatamente +5% → quita. 94,99 < −5% → não quita.
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-19", "105.00", "DEB AUT ENEL SP")),
                CYCLE_START, NEXT_PAYDAY, today)).isEmpty();
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-19", "95.00", "DEB AUT ENEL SP")),
                CYCLE_START, NEXT_PAYDAY, today)).isEmpty();
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-19", "94.99", "DEB AUT ENEL SP")),
                CYCLE_START, NEXT_PAYDAY, today)).hasSize(1);
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-19", "105.01", "DEB AUT ENEL SP")),
                CYCLE_START, NEXT_PAYDAY, today)).hasSize(1);
    }

    @Test
    void descriptionMustContainKeywordAsWholeWord() {
        var b = bill("Luz", "100.00", 20, "ENEL");
        LocalDate today = LocalDate.of(2026, 3, 21);
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-19", "100.00", "PAINEL SOLAR")),
                CYCLE_START, NEXT_PAYDAY, today)).hasSize(1);
    }

    @Test
    void usesNormalizedNameWhenNoKeyword() {
        var b = bill("Condomínio", "500.00", 10, null);
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-09", "500.00", "PAG BOLETO CONDOMINIO ED X")),
                CYCLE_START, NEXT_PAYDAY, LocalDate.of(2026, 3, 9))).isEmpty();
    }

    @Test
    void paymentTooEarlyOrOnCardDoesNotReconcile() {
        var b = bill("Internet", "99.90", 25, "VIVO");
        LocalDate today = LocalDate.of(2026, 3, 26);
        // 04/03 é 21 dias antes de 25/03 → fora da janela de 20 dias.
        assertThat(reconciler.pending(List.of(b), List.of(paid("2026-03-04", "99.90", "VIVO FIBRA")),
                CYCLE_START, NEXT_PAYDAY, today)).hasSize(1);
        var onCard = new Tx(CARD, AccountType.CREDIT_CARD, LocalDate.of(2026, 3, 24), new BigDecimal("-99.90"),
                TransactionCategory.BILLS, "VIVO FIBRA");
        assertThat(reconciler.pending(List.of(b), List.of(onCard), CYCLE_START, NEXT_PAYDAY, today)).hasSize(1);
    }

    // Expectativa alterada em 08/12/2026 (revisão Codex, achado 2): antes, contas no cartão eram sempre ignoradas
    // ("já estão na fatura"), o que tirava de C uma obrigação sem prova de que ela estava em F. Agora elas só saem
    // com uma compra no cartão que as comprove.
    @Test
    void billOnCardWithoutCardAccountFollowsItsOwnDueDate() {
        var netflix = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("55.90"), 15, true, null);
        assertThat(reconciler.pending(List.of(netflix), List.of(), CYCLE_START, NEXT_PAYDAY,
                LocalDate.of(2026, 3, 10))).singleElement().satisfies(p -> {
                    assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 3, 15));
                    assertThat(p.overdue()).isFalse();
                });
    }

    @Test
    void billOnCardLeavesOnlyWithMatchingCardPurchase() {
        // Cartão fecha dia 3 e vence dia 10: a cobrança de 15/02 cai na fatura de 10/03 (dentro de [05/03, 02/04]);
        // a de 15/03 cai na de 10/04, fora do ciclo.
        var card = new CashflowModel.CardAccount(CARD, "Cartão", 3, 10);
        var netflix = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("55.90"), 15, true, "NETFLIX");
        LocalDate today = LocalDate.of(2026, 3, 10);
        var other = new Tx(CARD, AccountType.CREDIT_CARD, LocalDate.of(2026, 2, 15), new BigDecimal("-55.90"),
                TransactionCategory.SHOPPING, "LOJA");
        assertThat(reconciler.pending(List.of(netflix), List.of(other), CYCLE_START, NEXT_PAYDAY, today,
                List.of(card))).singleElement().satisfies(p -> assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 3, 10)));
        var onChecking = new Tx(CHECKING, AccountType.CHECKING, LocalDate.of(2026, 2, 15), new BigDecimal("-55.90"),
                TransactionCategory.BILLS, "NETFLIX");
        assertThat(reconciler.pending(List.of(netflix), List.of(onChecking), CYCLE_START, NEXT_PAYDAY, today,
                List.of(card))).hasSize(1);
        var charged = new Tx(CARD, AccountType.CREDIT_CARD, LocalDate.of(2026, 2, 16), new BigDecimal("-55.90"),
                TransactionCategory.BILLS, "NETFLIX COM");
        assertThat(reconciler.pending(List.of(netflix), List.of(charged), CYCLE_START, NEXT_PAYDAY, today,
                List.of(card))).isEmpty();
    }

    @Test
    void severalCardsUseTheEarliestInvoiceDueInTheCycle() {
        // Cobrança de 15/02: cartão A (fecha 3, vence 10) → fatura de 10/03; cartão B (fecha 1, vence 8) → 08/03.
        var a = new CashflowModel.CardAccount(CARD, "A", 3, 10);
        var b = new CashflowModel.CardAccount(UUID.randomUUID(), "B", 1, 8);
        var bill = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("39.90"), 15, true, "NETFLIX");
        assertThat(reconciler.pending(List.of(bill), List.of(), CYCLE_START, NEXT_PAYDAY, LocalDate.of(2026, 3, 10),
                List.of(a, b))).singleElement().satisfies(p -> assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 3, 8)));
    }

    @Test
    void chargeFromPreviousYearReachesInvoiceDueInJanuaryCycle() {
        // Ciclo [05/01/2027, 05/02/2027]. Fecha 28, vence 10 do mês seguinte: a cobrança de 20/12/2026 fecha em
        // 28/12 e vence em 10/01/2027 (no ciclo); a de 20/01 vence em 10/02 (fora).
        var card = new CashflowModel.CardAccount(CARD, "Cartão", 28, 10);
        var bill = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("39.90"), 20, true, "NETFLIX");
        assertThat(reconciler.pending(List.of(bill), List.of(), LocalDate.of(2027, 1, 5), LocalDate.of(2027, 2, 5),
                LocalDate.of(2027, 1, 6), List.of(card))).singleElement()
                .satisfies(p -> assertThat(p.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10)));
    }

    @Test
    void onePurchaseProvesOnlyOneCharge() {
        // Duas contas iguais no mesmo cartão e dia; uma só compra comprova uma delas.
        var card = new CashflowModel.CardAccount(CARD, "Cartão", 3, 10);
        var one = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("39.90"), 15, true, "NETFLIX");
        var two = new BillDefinition(UUID.randomUUID(), "Netflix 2", new BigDecimal("39.90"), 15, true, "NETFLIX");
        var charged = new Tx(CARD, AccountType.CREDIT_CARD, LocalDate.of(2026, 2, 15), new BigDecimal("-39.90"),
                TransactionCategory.BILLS, "NETFLIX");
        assertThat(reconciler.pending(List.of(one, two), List.of(charged), CYCLE_START, NEXT_PAYDAY,
                LocalDate.of(2026, 3, 10), List.of(card))).hasSize(1);
    }

    @Test
    void purchaseOnAnUnknownCardDoesNotProveTheCharge() {
        var card = new CashflowModel.CardAccount(CARD, "Cartão", 3, 10);
        var bill = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("39.90"), 15, true, "NETFLIX");
        var elsewhere = new Tx(UUID.randomUUID(), AccountType.CREDIT_CARD, LocalDate.of(2026, 2, 15),
                new BigDecimal("-39.90"), TransactionCategory.BILLS, "NETFLIX");
        assertThat(reconciler.pending(List.of(bill), List.of(elsewhere), CYCLE_START, NEXT_PAYDAY,
                LocalDate.of(2026, 3, 10), List.of(card))).hasSize(1);
    }

    @Test
    void overdueUnpaidBillInCycleIsPendingAndFlagged() {
        var b = bill("Aluguel", "1200.00", 8, null);
        var pending = reconciler.pending(List.of(b), List.of(), CYCLE_START, NEXT_PAYDAY, LocalDate.of(2026, 3, 15));
        assertThat(pending).singleElement().satisfies(p -> assertThat(p.overdue()).isTrue());
    }

    @Test
    void billDueBeforeCycleStartIsNotCounted() {
        var b = bill("Água", "80.00", 3, "SABESP"); // 03/03 < início do ciclo 05/03; 03/04 > salário 02/04
        assertThat(reconciler.pending(List.of(b), List.of(), CYCLE_START, NEXT_PAYDAY, LocalDate.of(2026, 3, 10)))
                .isEmpty();
    }

    @Test
    void dueOnPaydayIsIncludedAndDay31ClampsInShortMonth() {
        var onPayday = bill("Escola", "300.00", 2, null);          // 02/04 = dia do salário → inclui
        var day31 = bill("Seguro", "60.00", 31, null);             // março tem 31 → 31/03
        var pending = reconciler.pending(List.of(onPayday, day31), List.of(), CYCLE_START, NEXT_PAYDAY,
                LocalDate.of(2026, 3, 10));
        assertThat(pending).extracting(BillReconciler.PendingBill::dueDate)
                .containsExactly(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 2));

        // Ciclo 05/04 → 05/05 (abril tem 30 dias): dia 31 → 30/04.
        var april = reconciler.pending(List.of(day31), List.of(), LocalDate.of(2026, 4, 2), LocalDate.of(2026, 5, 5),
                LocalDate.of(2026, 4, 10));
        assertThat(april).singleElement().satisfies(p -> assertThat(p.dueDate()).isEqualTo(LocalDate.of(2026, 4, 30)));
    }

    @Test
    void cycleCrossingYearFindsOccurrencesInBothYears() {
        var b = bill("Academia", "120.00", 28, null);
        var pending = reconciler.pending(List.of(b), List.of(), LocalDate.of(2026, 12, 4), LocalDate.of(2027, 1, 5),
                LocalDate.of(2026, 12, 10));
        assertThat(pending).extracting(BillReconciler.PendingBill::dueDate)
                .containsExactly(LocalDate.of(2026, 12, 28));

        var b2 = bill("Seguro", "60.00", 2, null);
        assertThat(reconciler.pending(List.of(b2), List.of(), LocalDate.of(2026, 12, 4), LocalDate.of(2027, 1, 5),
                LocalDate.of(2026, 12, 10))).extracting(BillReconciler.PendingBill::dueDate)
                .containsExactly(LocalDate.of(2027, 1, 2));
    }

    @Test
    void oneTransactionPaysAtMostOneOccurrence() {
        // Duas contas idênticas (ex.: duas parcelas iguais do mesmo credor) e um único pagamento.
        var a = bill("Parcela", "200.00", 10, "LOJA X");
        var b = bill("Parcela", "200.00", 10, "LOJA X");
        var pending = reconciler.pending(List.of(a, b), List.of(paid("2026-03-09", "200.00", "LOJA X")),
                CYCLE_START, NEXT_PAYDAY, LocalDate.of(2026, 3, 11));
        assertThat(pending).hasSize(1);
    }
}
