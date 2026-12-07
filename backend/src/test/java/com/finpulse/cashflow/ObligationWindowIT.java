package com.finpulse.cashflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * M-13 (R-07), ponta a ponta: fatura de cartão nunca paga cuja compra é mais antiga que a janela de 150 dias do
 * {@code CashflowService} (hoje 02/04/2026, janela a partir de 03/11/2025). A compra de 100,00 em 05/10/2025
 * pertence à fatura que fechou em 10/10 e venceu em 20/10/2025. Pela regra proposta (RF-I6), obrigação vencida e
 * não quitada continua em F. Limite: este teste mede o efeito combinado da consulta de 150 dias e do corte em
 * {@code cycleStart}/{@code ABSORBER_LOOKBACK_DAYS}; o corte do motor isolado está em CycleIntegrityTest M13.
 */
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

    /**
     * Controle: compra dentro da janela (05/01/2026, fatura vencida em 20/01) também sai com F = 0,00. Hoje o corte
     * em {@code cycleStart} já esconde a fatura vencida, então o vermelho abaixo mede o efeito combinado. Depois
     * que a S7-07 remover esse corte, este controle passa a separar o efeito da janela de 150 dias.
     */
    @Test
    void m13CharacterizesOverdueInvoiceInsideWindowAlsoVanishing() throws Exception {
        assertThat(safeBalanceField(userWithUnpaidPurchaseOn("2026-01-05"), "$.invoicesTotal")).isEqualTo("0.00");
    }

    @Test
    void m13CharacterizesUnpaidInvoiceOlderThanWindowVanishing() throws Exception {
        assertThat(safeBalanceField(userWithOldUnpaidInvoice(), "$.invoicesTotal")).isEqualTo("0.00");
    }

    @Test
    @Disabled("R-07: reproduz defeito; habilitar na S7-07")
    void m13UnpaidInvoiceOlderThanWindowStillCounts() throws Exception {
        assertThat(safeBalanceField(userWithOldUnpaidInvoice(), "$.invoicesTotal")).isEqualTo("100.00");
    }
}
