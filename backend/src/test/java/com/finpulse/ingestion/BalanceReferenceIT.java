package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import java.time.Instant;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * Efeitos persistidos da referência do saldo: extrato sem hora (M-01, M-02), fechamento legítimo (M-03),
 * extrato posterior que não contém um evento (M-04) e edição de metadados (M-07). Conta corrente de 1.500,00.
 */
class BalanceReferenceIT extends AbstractIntegrityIT {

    /** Confirmação explícita às 18h de 31/03, depois do instante do extrato (12h do mesmo dia). */
    private static final Instant CONFIRMED_EVENING = Instant.parse("2026-03-31T21:00:00Z");

    private void importClosingBalance(String bearer, String id) throws Exception {
        upload(bearer, id, "extrato.ofx", OfxStatementParserTest.SGML_V1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceUpdated").value(true));
    }

    private void manual(String bearer, String accountId, String day, String amount, String direction)
            throws Exception {
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'%s','direction':'%s',"
                                + "'description':'Lancamento exemplo'}", accountId, day, amount, direction)))
                .andExpect(status().isCreated());
    }

    // --- M-01: extrato do meio-dia depois de uma confirmação às 18h ---------------------------------------

    private String noonStatementAfterEveningConfirmation(String bearer) throws Exception {
        String id = checkingConfirmedAt(bearer, CONFIRMED_EVENING);
        upload(bearer, id, "meio-dia.ofx", bankOfx(bankStatement("BRL", "111", "3210.75",
                "20260331120000[-3:BRT]", trn("20260310", "-30.00", "A-0001", "MERCADO"))));
        return id;
    }

    @Test
    void m01CharacterizesEarlierStatementSameDayOverwritingLaterConfirmation() throws Exception {
        String id = noonStatementAfterEveningConfirmation(registerUser());
        assertThat(balance(id)).isEqualByComparingTo("3210.75");
    }

    @Test
    @Disabled("R-02: reproduz defeito; habilitar na S7-03")
    void m01EarlierStatementSameDayPreservesLaterConfirmation() throws Exception {
        String id = noonStatementAfterEveningConfirmation(registerUser());
        assertThat(balance(id)).isEqualByComparingTo("1500.00");
        assertThat(reference(id)).isEqualTo(CONFIRMED_EVENING);
    }

    // --- M-02 e M-03 -------------------------------------------------------------------------------------

    @Test
    void laterStatementSetsClosingBalance() throws Exception {
        String bearer = registerUser();
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        importClosingBalance(bearer, id);
        assertThat(balance(id)).isEqualByComparingTo("3210.75");
    }

    @Test
    @Disabled("R-02: referência civil do extrato; habilitar na S7-03")
    void statementPreservesBankReferenceDay() throws Exception {
        String bearer = registerUser();
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        importClosingBalance(bearer, id);
        assertThat(reference(id).atZone(clock.getZone()).toLocalDate()).isEqualTo("2026-03-31");
    }

    // --- M-04: extrato posterior que não contém um gasto já lançado --------------------------------------

    private String statementWithoutPendingExpense(String bearer) throws Exception {
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        manual(bearer, id, "2026-03-31", "50.00", "EXPENSE");
        assertThat(balance(id)).as("controle: delta da S6-03").isEqualByComparingTo("1450.00");
        // O extrato de 31/03 lista só movimentos de 02/03 e 05/03: o gasto de 31/03 não está nele.
        // Sem exigir balanceUpdated: não sobrescrever (false) é uma das saídas válidas.
        upload(bearer, id, "extrato.ofx", OfxStatementParserTest.SGML_V1).andExpect(status().isCreated());
        return id;
    }

    @Test
    void m04CharacterizesLaterStatementDiscardingPendingAdjustment() throws Exception {
        String id = statementWithoutPendingExpense(registerUser());
        assertThat(balance(id)).isEqualByComparingTo("3210.75");
    }

    @Test
    @Disabled("R-02: reproduz defeito; habilitar na S7-03")
    void m04LaterStatementWithoutTheEventKeepsTheAdjustment() throws Exception {
        String id = statementWithoutPendingExpense(registerUser());
        // Reaplicar o gasto sobre o extrato ou não sobrescrever; descartar os 50,00 é o único resultado inválido.
        assertThat(balance(id)).isIn(new java.math.BigDecimal("3160.75"), new java.math.BigDecimal("1450.00"));
    }

    // --- M-07: edição de metadados --------------------------------------------------------------------------

    @Test
    @Disabled("R-33: edição de metadados preserva a confirmação; habilitar na S7-12")
    void renamePreservesConfirmation() throws Exception {
        String bearer = registerUser();
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Principal','balance':'1500.00'}")))
                .andExpect(status().isOk());
        assertThat(reference(id)).isEqualTo(CONFIRMED);
    }

    /** Aba 1 abre o formulário com 1.500,00; aba 2 lança um gasto; aba 1 salva só o nome novo. */
    private String staleTabRenamesAfterExpense(String bearer) throws Exception {
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        manual(bearer, id, "2026-04-01", "100.00", "EXPENSE");
        assertThat(balance(id)).as("controle: delta da aba 2").isEqualByComparingTo("1400.00");
        // Status deliberadamente livre (200 hoje, 409 depois da S7-12): o teste mede só o efeito no saldo.
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("{'name':'Principal','balance':'1500.00'}")));
        return id;
    }

    @Test
    void m07CharacterizesStaleTabRenameRestoringOldBalance() throws Exception {
        String id = staleTabRenamesAfterExpense(registerUser());
        assertThat(balance(id)).isEqualByComparingTo("1500.00");
    }

    @Test
    @Disabled("R-33: reproduz defeito; habilitar na S7-12")
    void m07StaleTabRenameDoesNotLoseConcurrentExpense() throws Exception {
        String id = staleTabRenamesAfterExpense(registerUser());
        // 409 ou edição só de metadados: em qualquer caso o gasto da aba 2 permanece.
        assertThat(balance(id)).isEqualByComparingTo("1400.00");
    }
}
