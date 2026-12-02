package com.finpulse.transaction;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class TransactionIT extends AbstractIntegrationTest {

    private String createExpense(String bearer, String accountId, String date, String amount, String desc)
            throws Exception {
        var res = mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'%s','direction':'EXPENSE',"
                                + "'description':'%s'}", accountId, date, amount, desc)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.id");
    }

    @Test
    void createsManualExpenseWithNegativeAmountAndAutoCategory() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);

        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-02','amount':'25.9',"
                                + "'direction':'EXPENSE','description':'Padaria São João'}", account)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("-25.90"))
                .andExpect(jsonPath("$.category").value("GROCERIES"))
                .andExpect(jsonPath("$.categorySource").value("DEFAULT_RULE"))
                .andExpect(jsonPath("$.source").value("MANUAL"));
    }

    @Test
    void manualCategoryIsKeptAndIncomeIsPositive() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-05','amount':'100',"
                                + "'direction':'INCOME','description':'Venda bicicleta','category':'OTHER'}",
                                account)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("100.00"))
                .andExpect(jsonPath("$.category").value("OTHER"))
                .andExpect(jsonPath("$.categorySource").value("MANUAL"));
    }

    @Test
    void validatesManualTransaction() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        String tomorrow = LocalDate.now().plusDays(2).toString();
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'-5','description':''}",
                                account, tomorrow)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.occurredOn").exists())
                .andExpect(jsonPath("$.errors.amount").exists())
                .andExpect(jsonPath("$.errors.direction").exists())
                .andExpect(jsonPath("$.errors.description").exists());
    }

    @Test
    void listsWithFiltersAndPagination() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        createExpense(bearer, account, "2026-03-01", "10.00", "UBER TRIP");
        createExpense(bearer, account, "2026-03-02", "20.00", "IFOOD PEDIDO");
        createExpense(bearer, account, "2026-03-03", "30.00", "UBER TRIP");

        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].occurredOn").value("2026-03-03"));

        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("category", "TRANSPORT").param("from", "2026-03-02").param("to", "2026-03-31"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].amount").value("-30.00"));

        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("from", "2026-04-01").param("to", "2026-03-01"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void correctingCategoryCanLearnRuleAndReapplyToExisting() throws Exception {
        String bearer = registerUser();
        String account = createChecking(bearer);
        String first = createExpense(bearer, account, "2026-03-01", "15.00", "PIX ENVIADO CANTINA DA ANA");
        createExpense(bearer, account, "2026-03-08", "18.00", "PIX ENVIADO CANTINA DA ANA");
        createExpense(bearer, account, "2026-03-09", "99.00", "LOJA QUALQUER");

        mvc.perform(patch("/api/v1/transactions/" + first + "/category").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'category':'MEALS','learnRule':true}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learnedKeyword").value("CANTINA DA ANA"))
                .andExpect(jsonPath("$.reappliedCount").value(2))
                .andExpect(jsonPath("$.transaction.category").value("MEALS"))
                .andExpect(jsonPath("$.transaction.categorySource").value("MANUAL"));

        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("category", "MEALS"))
                .andExpect(jsonPath("$.totalElements").value(2));

        // Novas transações do mesmo estabelecimento usam a regra aprendida.
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-10','amount':'12',"
                                + "'direction':'EXPENSE','description':'PIX ENVIADO Cantina da Ana'}", account)))
                .andExpect(jsonPath("$.category").value("MEALS"))
                .andExpect(jsonPath("$.categorySource").value("USER_RULE"));
    }

    /** PRD §6.2.5 — B não lista, não corrige e não lança em conta de A. */
    @Test
    void isolatesTransactionsBetweenUsers() throws Exception {
        String alice = registerUser();
        String bob = registerUser();
        String aliceAccount = createChecking(alice);
        String aliceTx = createExpense(alice, aliceAccount, "2026-03-01", "10.00", "UBER");

        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bob)
                        .param("accountId", aliceAccount))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(patch("/api/v1/transactions/" + aliceTx + "/category").header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'category':'OTHER','learnRule':false}")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-01','amount':'1',"
                                + "'direction':'EXPENSE','description':'x'}", aliceAccount)))
                .andExpect(status().isNotFound());
    }
}
