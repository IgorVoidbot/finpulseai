package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * M-10 (R-03): o mesmo pagamento ou estorno de fatura chega por duas fontes e o efeito persistido no termo F.
 * Cartão com fechamento no dia 25 e vencimento no dia 5: a fatura de 25/03 (compras de 25/02 a 24/03) vence em
 * 05/04, dentro do ciclo iniciado em 02/04 (salário do dia 5 antecipado pela Sexta-feira Santa de 03/04/2026).
 * Compra de 20,00 em 02/03, estorno de 2,50 em 06/03, pagamento de 4,00 em 30/03, depois do fechamento. Pela regra proposta (RF-I4), cada evento conta uma vez: pendência de 13,50.
 */
class CrossSourceDuplicationIT extends AbstractIntegrityIT {

    private static final String CARD_CSV = """
            date,title,amount
            2026-03-02,Loja Exemplo,20.00
            2026-03-06,Estorno Loja Exemplo,-2.50
            2026-03-30,Pagamento recebido,-4.00
            """;

    /** O OFX do mesmo cartão repete o estorno e o pagamento, agora com FITID. */
    private static final String CARD_OFX = cardOfx("4111",
            trn("20260306", "2.50", "C-0002", "ESTORNO LOJA EXEMPLO"),
            trn("20260330", "4.00", "C-0003", "PAGAMENTO RECEBIDO"));

    /** Token do usuário e conta onde a segunda fonte chegou (cartão no caso CSV × OFX, corrente no manual × OFX). */
    private record Scenario(String bearer, String account) {
    }

    private String userWithCard() throws Exception {
        String bearer = registerUser();
        completeProfile(bearer);
        return bearer;
    }

    private String card(String bearer) throws Exception {
        return createAccount(bearer, json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':25,'dueDay':5}"));
    }

    private Scenario csvThenOfxOnCard() throws Exception {
        String bearer = userWithCard();
        String card = card(bearer);
        upload(bearer, card, "fatura.csv", CARD_CSV).andExpect(status().isCreated());
        assertThat(safeBalanceField(bearer, "$.invoicesTotal")).as("controle: só o CSV").isEqualTo("13.50");
        upload(bearer, card, "cartao.ofx", CARD_OFX).andExpect(status().isCreated());
        // Revisão do Codex (08/12/2026, achado 6): a contagem de linhas não fica aqui. Uma S7-04 que deduplique na
        // entrada grava menos linhas e é correta; a contagem atual (5) é só da caracterização.
        return new Scenario(bearer, card);
    }

    private Scenario manualThenOfxOnChecking() throws Exception {
        String bearer = userWithCard();
        String card = card(bearer);
        String checking = createChecking(bearer);
        upload(bearer, card, "fatura.csv", "date,title,amount\n2026-03-02,Loja Exemplo,20.00\n")
                .andExpect(status().isCreated());
        // Único cartão sem pagamento do lado do cartão: o motor usa as saídas CREDIT_CARD_PAYMENT da corrente.
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-30','amount':'4.00',"
                                + "'direction':'EXPENSE','description':'Pagamento fatura cartao',"
                                + "'category':'CREDIT_CARD_PAYMENT'}", checking)))
                .andExpect(status().isCreated());
        assertThat(safeBalanceField(bearer, "$.invoicesTotal")).as("controle: só o manual").isEqualTo("16.00");
        upload(bearer, checking, "corrente.ofx", bankOfx(bankStatement("BRL", "111", null, null,
                trn("20260330", "-4.00", "B-0001", "PAGAMENTO FATURA CARTAO"))))
                .andExpect(status().isCreated());
        return new Scenario(bearer, checking);
    }

    @Test
    void m10CharacterizesCsvAndOfxRefundAndPaymentCountedTwice() throws Exception {
        // Total 20 − 2,50 − 2,50 = 15,00; pagos 8,00; pendência 7,00 (otimista em 6,50).
        Scenario s = csvThenOfxOnCard();
        assertThat(transactionCount(s.account())).as("chaves CSV (HASH) e OFX (FITID) nunca coincidem").isEqualTo(5);
        assertThat(safeBalanceField(s.bearer(), "$.invoicesTotal")).isEqualTo("7.00");
    }

    @Test
    @Disabled("R-03: reproduz defeito; habilitar na S7-04")
    void m10CsvAndOfxOfSameCardCountEachEventOnce() throws Exception {
        assertThat(safeBalanceField(csvThenOfxOnCard().bearer(), "$.invoicesTotal")).isEqualTo("13.50");
    }

    @Test
    void m10CharacterizesManualAndImportedPaymentCountedTwice() throws Exception {
        // Pagos 8,00 em vez de 4,00: pendência 12,00 (otimista em 4,00).
        Scenario s = manualThenOfxOnChecking();
        assertThat(transactionCount(s.account())).as("manual (MANUAL:uuid) e OFX (FITID) coexistem").isEqualTo(2);
        assertThat(safeBalanceField(s.bearer(), "$.invoicesTotal")).isEqualTo("12.00");
    }

    @Test
    @Disabled("R-03: reproduz defeito; habilitar na S7-04")
    void m10ManualAndImportedPaymentCountOnce() throws Exception {
        assertThat(safeBalanceField(manualThenOfxOnChecking().bearer(), "$.invoicesTotal")).isEqualTo("16.00");
    }
}
