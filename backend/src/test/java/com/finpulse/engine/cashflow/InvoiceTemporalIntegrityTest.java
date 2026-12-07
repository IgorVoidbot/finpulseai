package com.finpulse.engine.cashflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Bordas: um estorno antes do fechamento, um pagamento depois e duas compras legítimas iguais. */
class InvoiceTemporalIntegrityTest {

    private static final CardAccount CARD = new CardAccount(new UUID(0, 1), "Cartão", 10, 20);

    private static Tx entry(int day, String amount, TransactionCategory category) {
        return new Tx(CARD.id(), AccountType.CREDIT_CARD, LocalDate.of(2026, 3, day),
                new BigDecimal(amount), category, "exemplo");
    }

    private static CardInvoiceCalculator.CardInvoice invoice(Tx... entries) {
        var invoices = new CardInvoiceCalculator().invoicesInCycle(List.of(CARD), List.of(entries),
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 1), LocalDate.of(2026, 3, 15));
        assertThat(invoices).hasSize(1);
        return invoices.getFirst();
    }

    @Test
    void m10ReconciledPaymentAndRefundEachAffectInvoiceOnce() {
        var result = invoice(entry(2, "-20.00", TransactionCategory.SHOPPING),
                entry(6, "2.50", TransactionCategory.SHOPPING),
                entry(12, "4.00", TransactionCategory.CREDIT_CARD_PAYMENT));
        assertThat(result.total()).isEqualByComparingTo("17.50");
        assertThat(result.paid()).isEqualByComparingTo("4.00");
        assertThat(result.pending()).isEqualByComparingTo("13.50");
    }

    @Test
    void m10PendingDependsOnMultiplicityOfPaymentAndRefundSnapshots() {
        var purchase = entry(2, "-20.00", TransactionCategory.SHOPPING);
        var refund = entry(6, "2.50", TransactionCategory.SHOPPING);
        var payment = entry(12, "4.00", TransactionCategory.CREDIT_CARD_PAYMENT);
        // Apenas o cálculo de F. O snapshot recebido pelo motor já perdeu a informação de fonte.
        assertThat(invoice(purchase, refund, payment, refund).pending()).isEqualByComparingTo("11.00");
        assertThat(invoice(purchase, refund, payment, payment).pending()).isEqualByComparingTo("9.50");
    }

    @Test
    void m11BothIdenticalPurchasesCountTowardsPendingInvoice() {
        var result = invoice(entry(2, "-2.50", TransactionCategory.SHOPPING),
                entry(2, "-2.50", TransactionCategory.SHOPPING));
        assertThat(result.pending()).isEqualByComparingTo("5.00");
    }
}
