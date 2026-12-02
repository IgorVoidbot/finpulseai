package com.finpulse.account;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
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

    @Test
    void updatesOwnAccount() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer);
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Principal','balance':'321.987'}")))
                .andExpect(status().isBadRequest()); // mais de 2 casas
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Principal','balance':'321.9'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Principal"))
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
        mvc.perform(put("/api/v1/accounts/" + aliceAccount).header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Hack','balance':'0'}")))
                .andExpect(status().isNotFound());
    }
}
