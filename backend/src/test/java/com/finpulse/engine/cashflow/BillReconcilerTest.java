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

    @Test
    void billsChargedOnCardAreIgnored() {
        var netflix = new BillDefinition(UUID.randomUUID(), "Netflix", new BigDecimal("55.90"), 15, true, null);
        assertThat(reconciler.pending(List.of(netflix), List.of(), CYCLE_START, NEXT_PAYDAY,
                LocalDate.of(2026, 3, 10))).isEmpty();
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
