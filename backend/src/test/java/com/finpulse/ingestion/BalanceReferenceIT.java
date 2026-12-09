package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import java.math.BigDecimal;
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
        manual(bearer, accountId, day, amount, direction, "Lancamento exemplo");
    }

    private void manual(String bearer, String accountId, String day, String amount, String direction,
            String description) throws Exception {
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'%s','direction':'%s',"
                                + "'description':'%s'}", accountId, day, amount, direction, description)))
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

    // --- M-01, M-03 e M-04 pareados: o mesmo gasto identificável G ------------------------------------------
    // Revisão do Codex (08/12/2026, achado 4): ordem temporal e inclusão financeira precisam ser medidas
    // separadamente. Base comum: confirmação às 18h de 31/03 com 1.500,00 e o gasto G (50,00 em 01/04,
    // "PADARIA EXEMPLO") lançado à mão depois dela, que o delta da S6-03 leva a 1.450,00. Varia só o extrato:
    //   M-01 pareado: extrato anterior à confirmação (31/03 12h). Barra "reaplicar G sobre um extrato anterior"
    //         (3.160,75); a separação temporal pura continua sendo o M-01 original (1.500,00, sem ajuste).
    //   M-03 pareado: posterior (01/04 20h), LISTA G e um boleto de 270,00 que o app não conhecia (LEDGERBAL
    //         1.180,00). Com o vínculo comprovado, vale o LEDGERBAL sem reaplicar G.
    //   M-04 pareado: idêntico ao M-03, mas SEM G (LEDGERBAL 1.230,00). Mesma ordem temporal, sem inclusão.
    // O LEDGERBAL fica abaixo de 1.450,00 de propósito: manter 1.450,00 em silêncio ignora o boleto e fica
    // otimista em 270,00 (PRD §0.5). Por isso 1.450,00 só é aceito junto do bloqueio que a ADR-001 exige para
    // a posição pendente ("uma divergência que comprometa o saldo impede liberar valor"), observado como
    // Saldo Livre indeterminado (safeToInvest nulo, PRD §12.2). "Reaplicar todo ajuste posterior" no M-03
    // contaria G duas vezes (1.130,00) e é recusado sempre.
    // G casa com a linha do banco por conta, dia, valor e descrição (o FITID do banco não é o MANUAL:uuid);
    // esse vínculo é da S7-04, por isso o M-04 pareado só pode ser habilitado com ela.

    private static final Instant G_STATEMENT_NOON_BEFORE = Instant.parse("2026-03-31T15:00:00Z");
    private static final String G_DESCRIPTION = "PADARIA EXEMPLO";
    private static final String G_LINE = trn("20260401", "-50.00", "B-0050", G_DESCRIPTION);
    private static final String BOLETO_LINE = trn("20260401", "-270.00", "B-0270", "BOLETO EXEMPLO");

    /** Corrente confirmada às 18h de 31/03 com G já lançado (1.450,00) e perfil completo para o Saldo Livre. */
    private String checkingWithExpenseG(String bearer) throws Exception {
        completeProfile(bearer);
        String id = checkingConfirmedAt(bearer, CONFIRMED_EVENING);
        manual(bearer, id, "2026-04-01", "50.00", "EXPENSE", G_DESCRIPTION);
        assertThat(balance(id)).as("controle: delta de G").isEqualByComparingTo("1450.00");
        assertThat(reference(id)).as("o delta não move a referência").isEqualTo(CONFIRMED_EVENING);
        // Base determinada antes do extrato: um Saldo Livre nulo depois dele só pode vir da importação, e não de
        // outra indeterminação (ex.: cobertura de histórico da S7-05). Quando houver motivo, exigir o da
        // divergência de conciliação também.
        assertThat(freeBalanceBlocked(bearer)).as("controle: Saldo Livre determinado antes do extrato").isFalse();
        return id;
    }

    /** Saldo Livre indeterminado: o bloqueio que torna aceitável manter a posição pendente. */
    private boolean freeBalanceBlocked(String bearer) throws Exception {
        return "null".equals(safeBalanceField(bearer, "$.safeToInvest"));
    }

    /** 1.180,00 (LEDGERBAL), ou 1.450,00 só com o Saldo Livre bloqueado. Qualquer outro valor é inválido. */
    private void assertLedgerOrBlockedPending(String bearer, String id) throws Exception {
        BigDecimal value = balance(id);
        if (value.compareTo(new BigDecimal("1450.00")) == 0) {
            assertThat(freeBalanceBlocked(bearer)).as("1.450,00 sem bloqueio ignora o boleto de 270,00").isTrue();
        } else {
            assertThat(value).isEqualByComparingTo("1180.00");
        }
    }

    private String pairedM01(String bearer) throws Exception {
        String id = checkingWithExpenseG(bearer);
        assertThat(G_STATEMENT_NOON_BEFORE).isBefore(CONFIRMED_EVENING);
        upload(bearer, id, "meio-dia.ofx", bankOfx(bankStatement("BRL", "111", "3210.75",
                "20260331120000[-3:BRT]", trn("20260310", "-30.00", "A-0001", "MERCADO"))))
                .andExpect(status().isCreated());
        return id;
    }

    private String pairedLaterStatement(String bearer, boolean listsG) throws Exception {
        String id = checkingWithExpenseG(bearer);
        String statement = listsG
                ? bankStatementUntil("20260401", "BRL", "111", "1180.00", "20260401200000[-3:BRT]",
                        G_LINE, BOLETO_LINE)
                : bankStatementUntil("20260401", "BRL", "111", "1230.00", "20260401200000[-3:BRT]",
                        BOLETO_LINE);
        // Sem exigir balanceUpdated: manter a posição pendente (false) é uma das saídas válidas.
        upload(bearer, id, "noite.ofx", bankOfx(statement)).andExpect(status().isCreated());
        return id;
    }

    @Test
    void m01PairedCharacterizesEarlierStatementDiscardingLaterExpense() throws Exception {
        String id = pairedM01(registerUser());
        // Hoje só o dia civil é comparado: o extrato das 12h vence a confirmação das 18h e G some.
        assertThat(balance(id)).isEqualByComparingTo("3210.75");
    }

    @Test
    @Disabled("R-02: reproduz defeito; habilitar na S7-03")
    void m01PairedEarlierStatementKeepsConfirmationAndLaterExpense() throws Exception {
        String id = pairedM01(registerUser());
        // Valor exato: reaplicar G sobre um extrato anterior à confirmação (3.160,75) também é inválido.
        assertThat(balance(id)).isEqualByComparingTo("1450.00");
        assertThat(reference(id)).isEqualTo(CONFIRMED_EVENING);
    }

    /**
     * Controle: extrato posterior que lista G. Hoje dá 1.180,00. Uma S7-03 sem o vínculo da S7-04 pode manter
     * 1.450,00 como pendente, desde que bloqueie o Saldo Livre; reaplicar G (1.130,00) nunca é aceito.
     */
    @Test
    void m03PairedLaterStatementListingTheExpenseSetsLedgerWithoutReapplyingIt() throws Exception {
        String bearer = registerUser();
        String id = pairedLaterStatement(bearer, true);
        assertLedgerOrBlockedPending(bearer, id);
    }

    @Test
    void m04PairedCharacterizesLaterStatementWithoutTheExpenseDiscardingIt() throws Exception {
        String id = pairedLaterStatement(registerUser(), false);
        assertThat(balance(id)).isEqualByComparingTo("1230.00");
    }

    @Test
    @Disabled("R-02: reproduz defeito; habilitar na S7-04 (precisa do vínculo manual × OFX, além da S7-03)")
    void m04PairedLaterStatementWithoutTheExpenseKeepsIt() throws Exception {
        String bearer = registerUser();
        String id = pairedLaterStatement(bearer, false);
        // G reaplicado sobre o extrato (1.180,00) ou posição pendente com o Saldo Livre bloqueado (1.450,00).
        // 1.230,00 apaga G; 1.450,00 sem bloqueio ignora o boleto.
        assertLedgerOrBlockedPending(bearer, id);
    }

    // --- M-07: edição de metadados --------------------------------------------------------------------------

    @Test
    void renamePreservesConfirmation() throws Exception {
        String bearer = registerUser();
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        // Contrato da S7-12: o PUT de metadados não transporta saldo (enviá-lo dá 400).
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Principal'}")))
                .andExpect(status().isOk());
        assertThat(reference(id)).isEqualTo(CONFIRMED);
    }

    /** Aba 1 abre o formulário com 1.500,00; aba 2 lança um gasto; aba 1 salva só o nome novo. */
    private String staleTabRenamesAfterExpense(String bearer) throws Exception {
        String id = checkingConfirmedAt(bearer, CONFIRMED);
        manual(bearer, id, "2026-04-01", "100.00", "EXPENSE");
        assertThat(balance(id)).as("controle: delta da aba 2").isEqualByComparingTo("1400.00");
        // A aba antiga (bundle anterior) ainda envia o saldo carregado; desde a S7-12 o PUT o recusa com 400.
        // O teste mede o efeito no saldo.
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("{'name':'Principal','balance':'1500.00'}")));
        return id;
    }

    // A caracterização do comportamento anterior (saldo voltava a 1.500,00, o gasto se perdia) saiu da suíte na
    // S7-12; o resultado observado fica registrado na MATRIX.md (M-07) e em docs/integrity/EVIDENCIA.txt.
    @Test
    void m07StaleTabRenameDoesNotLoseConcurrentExpense() throws Exception {
        String id = staleTabRenamesAfterExpense(registerUser());
        // 409 ou edição só de metadados: em qualquer caso o gasto da aba 2 permanece.
        assertThat(balance(id)).isEqualByComparingTo("1400.00");
    }
}
