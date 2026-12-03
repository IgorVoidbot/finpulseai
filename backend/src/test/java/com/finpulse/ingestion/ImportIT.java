package com.finpulse.ingestion;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

class ImportIT extends AbstractIntegrationTest {

    private static byte[] fixture(String name) throws Exception {
        try (InputStream in = ImportIT.class.getResourceAsStream("/fixtures/" + name)) {
            return in.readAllBytes();
        }
    }

    private ResultActions upload(String bearer, String accountId, String filename, byte[] content,
            String... params) throws Exception {
        var req = multipart("/api/v1/imports")
                .file(new MockMultipartFile("file", filename, MediaType.TEXT_PLAIN_VALUE, content))
                .param("accountId", accountId)
                .header(HttpHeaders.AUTHORIZATION, bearer);
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i], params[i + 1]);
        }
        return mvc.perform(req);
    }

    /** Fluxo ponta a ponta da Sprint 1: registro → login → conta → importação → listagem → reimportação. */
    @Test
    void endToEndCsvImportIsIdempotent() throws Exception {
        String email = uniqueEmail();
        registerUser(email);
        var login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'%s'}", email, PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        String bearer = "Bearer " + JsonPath.read(login.getResponse().getContentAsString(), "$.accessToken");
        String account = createChecking(bearer);
        byte[] csv = fixture("extrato-latin1.csv");

        // 7 linhas de dados: 1 SALDO ignorada, 2 cafés idênticos legítimos, 1 sem categoria conhecida.
        upload(bearer, account, "extrato.csv", csv)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.format").value("CSV"))
                .andExpect(jsonPath("$.imported").value(6))
                .andExpect(jsonPath("$.duplicates").value(0))
                .andExpect(jsonPath("$.uncategorized").value(3))
                .andExpect(jsonPath("$.balanceUpdated").value(false));

        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("accountId", account))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[0].description").value("PAGTO SALÁRIO EMPRESA"))
                .andExpect(jsonPath("$.content[0].category").value("INCOME"))
                .andExpect(jsonPath("$.content[0].amount").value("4500.00"))
                .andExpect(jsonPath("$.content[0].source").value("CSV"));

        upload(bearer, account, "extrato.csv", csv)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imported").value(0))
                .andExpect(jsonPath("$.duplicates").value(6));
    }

    @Test
    void ofxImportUsesFitIdAndUpdatesCheckingBalance() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        byte[] ofx = OfxStatementParserTest.SGML_V1.getBytes(StandardCharsets.US_ASCII);

        upload(bearer, account, "extrato.ofx", ofx)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.format").value("OFX"))
                .andExpect(jsonPath("$.imported").value(2))
                .andExpect(jsonPath("$.balanceUpdated").value(false)); // DTASOF (31/03/2026) é anterior a hoje

        upload(bearer, account, "extrato.ofx", ofx)
                .andExpect(jsonPath("$.imported").value(0))
                .andExpect(jsonPath("$.duplicates").value(2));
    }

    @Test
    void ofxWithRecentBalanceUpdatesAccount() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        String today = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"))
                .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String ofx = OfxStatementParserTest.SGML_V1.replace("<DTASOF>20260331", "<DTASOF>" + today);

        upload(bearer, account, "extrato.ofx", ofx.getBytes(StandardCharsets.US_ASCII))
                .andExpect(jsonPath("$.balanceUpdated").value(true));
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$[0].balance").value("3210.75"));
    }

    /** S6-03: o ajuste por lançamento manual não muda as regras de importação. */
    @Test
    void csvNeverChangesBalanceAndOfxStillOverwritesWithLedgerBalance() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer); // 1.500,00
        String today = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")).toString();

        upload(bearer, account, "extrato.csv", fixture("extrato-latin1.csv")).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$[0].balance").value("1500.00"));

        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'35.00','direction':'EXPENSE',"
                                + "'description':'Cinema','category':'LEISURE'}", account, today)))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$[0].balance").value("1465.00"));

        // OFX do dia substitui pelo LEDGERBAL (que já reflete o banco), sem somar nem descontar nada.
        String ofx = OfxStatementParserTest.SGML_V1.replace("<DTASOF>20260331",
                "<DTASOF>" + today.replace("-", ""));
        upload(bearer, account, "extrato.ofx", ofx.getBytes(StandardCharsets.US_ASCII))
                .andExpect(jsonPath("$.balanceUpdated").value(true));
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$[0].balance").value("3210.75"));
    }

    @Test
    void cardCsvInvertsPositiveExpensesByDefault() throws Exception {
        String bearer = registerUser();
        String card = createAccount(bearer,
                json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':3,'dueDay':10}"));
        String csv = "date,title,amount\n2026-03-10,Uber *Trip,23.90\n2026-03-12,Pagamento recebido,-500.00\n";

        upload(bearer, card, "fatura.csv", csv.getBytes(StandardCharsets.UTF_8))
                .andExpect(jsonPath("$.imported").value(2));
        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("accountId", card))
                .andExpect(jsonPath("$.content[0].amount").value("500.00"))
                .andExpect(jsonPath("$.content[0].category").value("CREDIT_CARD_PAYMENT"))
                .andExpect(jsonPath("$.content[1].amount").value("-23.90"))
                .andExpect(jsonPath("$.content[1].category").value("TRANSPORT"));
    }

    @Test
    void invalidFilesReturnProblemDetailsAndPersistNothing() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        String bad = "Data;Descricao;Valor\n01/03/2026;OK;-1,00\n32/03/2026;RUIM;-1,00\n";

        upload(bearer, account, "ruim.csv", bad.getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Arquivo inválido"))
                .andExpect(jsonPath("$.line").value(3));
        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$.totalElements").value(0));

        upload(bearer, account, "vazio.csv", new byte[0])
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void cannotImportIntoAnotherUsersAccount() throws Exception {
        String alice = registerUser();
        String bob = registerUser();
        String aliceAccount = createChecking(alice);

        upload(bob, aliceAccount, "x.csv", "Data;Descricao;Valor\n01/03/2026;X;-1,00\n".getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
