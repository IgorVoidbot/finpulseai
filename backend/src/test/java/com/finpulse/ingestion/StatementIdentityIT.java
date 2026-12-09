package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import java.util.UUID;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * M-08 (R-34): efeitos persistidos de um OFX cuja origem não corresponde à conta escolhida. Conta A corrente de
 * 1.500,00 confirmada em 30/03 12:00. Pela regra proposta (RF-I10), nenhuma escrita financeira (saldo ou
 * transação) acontece sem identidade e moeda verificadas; o modo de recusa (erro ou resolução da D-09) fica para
 * a S7-03, então os vermelhos afirmam só a ausência de efeito e os uploads não verificam status.
 *
 * <p>Desde 09/12/2026 (achado 6 do Codex), as variantes de moeda e de vários extratos partem de uma conta A
 * que já aceitou um extrato próprio (ACCTID 111), para que recusar todo vínculo desconhecido não baste; a
 * variante 3 aceita "recusado" ou "separado por conta", com valores exatos. Resta a ressalva da D-09: o controle
 * (aqui e na variante 1) pressupõe vínculo automático na primeira importação; se a D-09 exigir vínculo explícito,
 * criá-lo no preparo, antes do extrato.
 */
class StatementIdentityIT extends AbstractIntegrityIT {

    /**
     * Conta A que já aceitou um extrato próprio (BRL, ACCTID 111, LEDGERBAL 2.000,00) com a referência recolocada
     * em 31/03. Revisão do Codex (08/12/2026, achado 6): sem este controle, uma correção que só recuse vínculo
     * desconhecido faria passar as variantes de moeda e de vários extratos sem checar CURDEF nem vários STMTRS. Com
     * ele, recusar tudo quebra o controle. Se a D-09 exigir vínculo explícito, criá-lo aqui, antes do extrato.
     */
    private String accountAWithOwnStatement(String bearer) throws Exception {
        String a = checkingConfirmedAt(bearer, CONFIRMED);
        upload(bearer, a, "a.ofx", bankOfx(bankStatement("BRL", "111", "2000.00", "20260331",
                trn("20260309", "-10.00", "A-0000", "PADARIA EXEMPLO")))).andExpect(status().isCreated());
        assertThat(balance(a)).as("controle: extrato BRL da própria conta aceito").isEqualByComparingTo("2000.00");
        assertThat(hasFitId(a, "A-0000")).as("controle: movimento da própria conta gravado").isTrue();
        // Account grava Instant.now() do sistema ao confirmar; recoloca a referência no dia do extrato (31/03).
        jdbc.update("update accounts set balance_updated_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.parse("2026-03-31T15:00:00Z")), UUID.fromString(a));
        return a;
    }

    private boolean hasFitId(String accountId, String fitId) {
        return jdbc.queryForObject("select count(*) from transactions where account_id = ? and external_id = ?",
                Integer.class, UUID.fromString(accountId), fitId) > 0;
    }

    /** Variante 1: A recebe primeiro o próprio extrato (ACCTID 111) e depois o da conta 222. */
    private String accountAAfterStatementOfB(String bearer) throws Exception {
        String a = checkingConfirmedAt(bearer, CONFIRMED);
        upload(bearer, a, "a.ofx", bankOfx(bankStatement("BRL", "111", "2000.00", "20260331",
                trn("20260310", "-30.00", "A-0001", "MERCADO EXEMPLO")))).andExpect(status().isCreated());
        assertThat(balance(a)).as("controle: extrato da própria conta").isEqualByComparingTo("2000.00");
        // Account grava Instant.now() do sistema ao confirmar; recoloca a referência no dia do extrato (31/03).
        jdbc.update("update accounts set balance_updated_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.parse("2026-03-31T15:00:00Z")), UUID.fromString(a));
        upload(bearer, a, "b.ofx", bankOfx(bankStatement("BRL", "222", "9999.00", "20260401",
                trn("20260401", "-50.00", "B-0001", "OUTRA CONTA"))));
        return a;
    }

    private String accountAAfterForeignCurrency(String bearer) throws Exception {
        String a = accountAWithOwnStatement(bearer);
        // DTASOF posterior ao do controle: sem referência repetida (ADR-001), só a moeda decide.
        upload(bearer, a, "usd.ofx", bankOfx(bankStatement("USD", "111", "100.00", "20260401",
                trn("20260320", "-10.00", "U-0001", "FOREIGN STORE"))));
        return a;
    }

    private String accountAAfterTwoStatementsInOneFile(String bearer) throws Exception {
        String a = accountAWithOwnStatement(bearer);
        // O bloco da 111 tem DTASOF posterior ao do controle: separado por conta, o LEDGERBAL 1.000 vale sem empate
        // de referência (a ADR-001 preservaria a divergência num empate).
        upload(bearer, a, "dois.ofx", bankOfx(
                bankStatement("BRL", "111", "1000.00", "20260401", trn("20260310", "-30.00", "A-0001", "MERCADO")),
                bankStatement("BRL", "222", "5000.00", "20260331", trn("20260311", "-70.00", "B-0001", "OUTRA"))));
        return a;
    }

    private String accountAAfterStatementWithoutAcctId(String bearer) throws Exception {
        String a = checkingConfirmedAt(bearer, CONFIRMED);
        upload(bearer, a, "sem-id.ofx", bankOfx(bankStatement("BRL", null, "700.00", "20260331",
                trn("20260315", "-20.00", "N-0001", "SEM IDENTIDADE"))));
        return a;
    }

    @Test
    void m08CharacterizesStatementOfAnotherAccountOverwritingBalance() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterStatementOfB(bearer);
        assertThat(balance(a)).isEqualByComparingTo("9999.00");
        assertThat(hasFitId(a, "B-0001")).isTrue();
    }

    @Test
    @Disabled("R-34: reproduz defeito; habilitar na S7-03")
    void m08StatementOfAnotherAccountWritesNothing() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterStatementOfB(bearer);
        assertThat(balance(a)).isEqualByComparingTo("2000.00");
        assertThat(hasFitId(a, "B-0001")).isFalse();
    }

    @Test
    void m08CharacterizesForeignCurrencyStatementOverwritingBalance() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterForeignCurrency(bearer);
        assertThat(balance(a)).isEqualByComparingTo("100.00");
        assertThat(hasFitId(a, "U-0001")).isTrue();
    }

    @Test
    @Disabled("R-34: reproduz defeito; habilitar na S7-03")
    void m08ForeignCurrencyStatementWritesNothing() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterForeignCurrency(bearer);
        // Mesma conta e mesmo ACCTID do controle aceito: só a moeda impede a escrita.
        assertThat(balance(a)).isEqualByComparingTo("2000.00");
        assertThat(hasFitId(a, "U-0001")).isFalse();
    }

    @Test
    void m08CharacterizesTwoStatementsMergedIntoOneAccount() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterTwoStatementsInOneFile(bearer);
        assertThat(balance(a)).as("primeiro LEDGERBAL do arquivo").isEqualByComparingTo("1000.00");
        assertThat(hasFitId(a, "A-0001")).isTrue();
        assertThat(hasFitId(a, "B-0001")).isTrue();
    }

    @Test
    @Disabled("R-34: reproduz defeito; habilitar na S7-03")
    void m08TwoStatementsAreNeverMerged() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterTwoStatementsInOneFile(bearer);
        // Recusado por inteiro (nada muda) ou separado por conta (só a parte do ACCTID 111 entra na A). Em nenhum
        // caso a A recebe o movimento ou o saldo da 222, nem uma combinação dos dois extratos.
        assertThat(hasFitId(a, "B-0001")).isFalse();
        if (hasFitId(a, "A-0001")) {
            assertThat(balance(a)).as("separado: vale o LEDGERBAL do extrato da 111").isEqualByComparingTo("1000.00");
            assertThat(transactionCount(a)).as("separado: controle e A-0001, nada da 222").isEqualTo(2);
        } else {
            assertThat(balance(a)).as("recusado: o arquivo não escreve nada").isEqualByComparingTo("2000.00");
            assertThat(transactionCount(a)).isEqualTo(1);
        }
    }

    @Test
    void m08CharacterizesStatementWithoutAcctIdWriting() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterStatementWithoutAcctId(bearer);
        assertThat(balance(a)).isEqualByComparingTo("700.00");
        assertThat(hasFitId(a, "N-0001")).isTrue();
    }

    @Test
    @Disabled("R-34: reproduz defeito; habilitar na S7-03")
    void m08StatementWithoutAcctIdWritesNothingBeforeLinkResolution() throws Exception {
        String bearer = registerUser();
        String a = accountAAfterStatementWithoutAcctId(bearer);
        assertThat(balance(a)).isEqualByComparingTo("1500.00");
        assertThat(transactionCount(a)).isZero();
    }
}
