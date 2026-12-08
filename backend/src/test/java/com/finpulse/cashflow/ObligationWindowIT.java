package com.finpulse.cashflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import org.junit.jupiter.api.Test;

/** Fatura antiga sem quitação deve continuar no Saldo Livre, mesmo além da janela de transações recentes. */
class ObligationWindowIT extends AbstractIntegrityIT {

    private String userWithUnpaidPurchaseOn(String day) throws Exception {
        String bearer = registerUser();
        completeProfile(bearer);
        String card = createAccount(bearer,
                json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':10,'dueDay':20}"));
        upload(bearer, card, "fatura-antiga.csv", "date,title,amount\n" + day + ",Loja Exemplo,100.00\n")
                .andExpect(status().isCreated());
        assertThat(transactionCount(card)).as("a compra está persistida").isEqualTo(1);
        return bearer;
    }

    private String userWithOldUnpaidInvoice() throws Exception {
        return userWithUnpaidPurchaseOn("2025-10-05");
    }

    @Test
    void m13OverdueInvoiceInsideRecentWindowStillCountsAfterRollover() throws Exception {
        assertThat(safeBalanceField(userWithUnpaidPurchaseOn("2026-01-05"), "$.invoicesTotal"))
                .isEqualTo("100.00");
    }

    @Test
    void m13UnpaidInvoiceOlderThanWindowStillCounts() throws Exception {
        assertThat(safeBalanceField(userWithOldUnpaidInvoice(), "$.invoicesTotal")).isEqualTo("100.00");
    }
}
