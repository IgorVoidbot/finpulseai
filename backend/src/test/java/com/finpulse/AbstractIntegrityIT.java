package com.finpulse;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.config.TimeConfig;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Base dos ITs da investigação S7-01. Declarar o relógio aqui faz todas as subclasses compartilharem um único
 * contexto Spring. O relógio injetado vale 02/04/2026 12:00 em São Paulo; {@code Account} ainda grava
 * {@code Instant.now()} direto (achado da S7-01, corrigido na S7-02), por isso a confirmação é posicionada via JDBC.
 * Todos os dados são fictícios.
 */
public abstract class AbstractIntegrityIT extends AbstractIntegrationTest {

    /** Confirmação inicial padrão: 30/03/2026 12:00 em São Paulo. */
    protected static final Instant CONFIRMED = Instant.parse("2026-03-30T15:00:00Z");

    @TestBean(methodName = "investigationClock")
    protected Clock clock;

    static Clock investigationClock() {
        return Clock.fixed(Instant.parse("2026-04-02T15:00:00Z"), TimeConfig.BRAZIL);
    }

    @Autowired
    protected JdbcTemplate jdbc;

    /** Conta corrente de 1.500,00 com a confirmação posicionada em {@code confirmedAt}. */
    protected String checkingConfirmedAt(String bearer, Instant confirmedAt) throws Exception {
        String id = createChecking(bearer);
        jdbc.update("update accounts set balance_updated_at = ? where id = ?", Timestamp.from(confirmedAt),
                UUID.fromString(id));
        return id;
    }

    protected BigDecimal balance(String accountId) {
        return jdbc.queryForObject("select balance from accounts where id = ?", BigDecimal.class,
                UUID.fromString(accountId));
    }

    protected Instant reference(String accountId) {
        return jdbc.queryForObject("select balance_updated_at from accounts where id = ?", Timestamp.class,
                UUID.fromString(accountId)).toInstant();
    }

    protected int transactionCount(String accountId) {
        return jdbc.queryForObject("select count(*) from transactions where account_id = ?", Integer.class,
                UUID.fromString(accountId));
    }

    protected ResultActions upload(String bearer, String accountId, String filename, String content)
            throws Exception {
        return mvc.perform(multipart("/api/v1/imports")
                .file(new MockMultipartFile("file", filename, MediaType.TEXT_PLAIN_VALUE,
                        content.getBytes(StandardCharsets.UTF_8)))
                .param("accountId", accountId).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    /**
     * Perfil para o Saldo Livre: salário no dia 5. Com o relógio fixo, o ciclo começa em 02/04 (o dia 5 de abril
     * cai num domingo e 03/04/2026 é Sexta-feira Santa). As quatro categorias essenciais vêm declaradas. Desde
     * 10/12/2026 (critério I3 do PRD §12.2), uma categoria sem estimativa deixa o Saldo Livre indeterminado; as três
     * declaradas como zero produzem os mesmos números de antes (a categoria sem dados contava zero) e mantêm os
     * controles "Saldo Livre determinado".
     */
    protected void completeProfile(String bearer) throws Exception {
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'900.00',"
                                + "'estimateMealsMonthly':'0','estimateTransportMonthly':'0',"
                                + "'estimateHealthMonthly':'0'}")))
                .andExpect(status().isOk());
    }

    protected String safeBalanceField(String bearer, String path) throws Exception {
        String body = mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Object value = JsonPath.read(body, path);
        return String.valueOf(value);
    }

    // --- OFX fictício -------------------------------------------------------------------------------------

    protected static String trn(String posted, String amount, String fitId, String memo) {
        return "<STMTTRN>\n<TRNTYPE>OTHER\n<DTPOSTED>" + posted + "\n<TRNAMT>" + amount + "\n<FITID>" + fitId
                + "\n<MEMO>" + memo + "\n</STMTTRN>\n";
    }

    /** Bloco {@code STMTRS} de conta; {@code acctId}, {@code ledger} e {@code asOf} podem ser {@code null}. */
    protected static String bankStatement(String currency, String acctId, String ledger, String asOf,
            String... transactions) {
        return bankStatementUntil("20260331", currency, acctId, ledger, asOf, transactions);
    }

    /** Como {@link #bankStatement}, com o fim do período ({@code DTEND}) explícito. */
    protected static String bankStatementUntil(String dtEnd, String currency, String acctId, String ledger,
            String asOf, String... transactions) {
        StringBuilder sb = new StringBuilder("<STMTTRNRS><STMTRS>\n<CURDEF>").append(currency).append('\n');
        if (acctId != null) {
            sb.append("<BANKACCTFROM>\n<BANKID>999\n<ACCTID>").append(acctId)
                    .append("\n<ACCTTYPE>CHECKING\n</BANKACCTFROM>\n");
        }
        sb.append("<BANKTRANLIST>\n<DTSTART>20260301\n<DTEND>").append(dtEnd).append('\n');
        for (String t : transactions) {
            sb.append(t);
        }
        sb.append("</BANKTRANLIST>\n");
        if (ledger != null) {
            sb.append("<LEDGERBAL>\n<BALAMT>").append(ledger).append("\n<DTASOF>").append(asOf)
                    .append("\n</LEDGERBAL>\n");
        }
        return sb.append("</STMTRS></STMTTRNRS>\n").toString();
    }

    protected static String bankOfx(String... statements) {
        return header() + "<OFX>\n<BANKMSGSRSV1>\n" + String.join("", statements) + "</BANKMSGSRSV1>\n</OFX>\n";
    }

    protected static String cardOfx(String acctId, String... transactions) {
        StringBuilder sb = new StringBuilder(header()).append("<OFX>\n<CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS>\n")
                .append("<CURDEF>BRL\n<CCACCTFROM>\n<ACCTID>").append(acctId).append("\n</CCACCTFROM>\n")
                .append("<BANKTRANLIST>\n<DTSTART>20260301\n<DTEND>20260331\n");
        for (String t : transactions) {
            sb.append(t);
        }
        return sb.append("</BANKTRANLIST>\n</CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1>\n</OFX>\n").toString();
    }

    private static String header() {
        return "OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\nENCODING:USASCII\nCHARSET:1252\n\n";
    }
}
