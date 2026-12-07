package com.finpulse.account;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class AccountIT extends AbstractIntegrationTest {

    @Test
    void createsAndListsAccounts() throws Exception {
        String bearer = registerUser();
        createChecking(bearer);
        createAccount(bearer, json("{'name':'Nubank','type':'CREDIT_CARD','closingDay':3,'dueDay':10}"));

        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("CHECKING"))
                .andExpect(jsonPath("$[0].balance").value("1500.00"))
                .andExpect(jsonPath("$[1].closingDay").value(3))
                .andExpect(jsonPath("$[1].balance").value("0.00"));
    }

    @Test
    void enforcesCardCycleRules() throws Exception {
        String bearer = registerUser();
        mvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Cartão','type':'CREDIT_CARD'}")))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Corrente','type':'CHECKING','dueDay':10}")))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'','type':'PIGGY'}")))
                .andExpect(status().isBadRequest());
    }

    // Expectativa alterada na S7-12 (R-33, D-08): o PUT deixou de transportar saldo. O nome continua sendo
    // atualizado pelo PUT; a validação e a normalização do saldo (2 casas, 321,9 → 321,90) passaram para a
    // confirmação explícita, coberta aqui e em AccountBalanceConfirmationIT.
    @Test
    void updatesOwnAccount() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer);
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Principal'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Principal"))
                .andExpect(jsonPath("$.balance").value("1500.00"));
        int version = JsonPath.read(mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getContentAsString(), "$[0].version");
        mvc.perform(put("/api/v1/accounts/" + id + "/balance").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'balance':'321.987','expectedVersion':%d}", version)))
                .andExpect(status().isBadRequest()); // mais de 2 casas
        mvc.perform(put("/api/v1/accounts/" + id + "/balance").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'balance':'321.9','expectedVersion':%d}", version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("321.90"));
    }

    /** PRD §6.2.5 — usuário B não lê nem altera contas de A (e não descobre que existem). */
    @Test
    void isolatesAccountsBetweenUsers() throws Exception {
        String alice = registerUser();
        String bob = registerUser();
        String aliceAccount = createChecking(alice);

        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        // Corpo sem saldo desde a S7-12 (com saldo a validação daria 400 antes de chegar à checagem de dono).
        mvc.perform(put("/api/v1/accounts/" + aliceAccount).header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Hack'}")))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/accounts/" + aliceAccount + "/balance").header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'balance':'0','expectedVersion':0}")))
                .andExpect(status().isNotFound());
    }
}
