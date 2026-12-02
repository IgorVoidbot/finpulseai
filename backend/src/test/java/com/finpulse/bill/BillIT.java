package com.finpulse.bill;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

class BillIT extends AbstractIntegrationTest {

    private String createBill(String bearer, String body) throws Exception {
        var res = mvc.perform(post("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.id");
    }

    @Test
    void crudLifecycle() throws Exception {
        String bearer = registerUser();
        String id = createBill(bearer, json("{'name':'Luz','amount':'150.5','dueDay':20,"
                + "'paymentMethod':'ACCOUNT','matchKeyword':'Enel São Paulo'}"));
        createBill(bearer, json("{'name':'Netflix','amount':'55.90','dueDay':5,'paymentMethod':'CREDIT_CARD'}"));

        mvc.perform(get("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Netflix"))          // ordenado por dia de vencimento
                .andExpect(jsonPath("$[1].amount").value("150.50"))
                .andExpect(jsonPath("$[1].matchKeyword").value("ENEL SAO PAULO"))
                .andExpect(jsonPath("$[1].active").value(true));

        mvc.perform(put("/api/v1/bills/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Energia','amount':'160','dueDay':31,'paymentMethod':'ACCOUNT',"
                                + "'active':false}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Energia"))
                .andExpect(jsonPath("$.dueDay").value(31))
                .andExpect(jsonPath("$.matchKeyword").doesNotExist())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(delete("/api/v1/bills/" + id).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void validatesBill() throws Exception {
        String bearer = registerUser();
        mvc.perform(post("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'','amount':'0','dueDay':32,'matchKeyword':'ab'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.amount").exists())
                .andExpect(jsonPath("$.errors.dueDay").exists())
                .andExpect(jsonPath("$.errors.paymentMethod").exists())
                .andExpect(jsonPath("$.errors.matchKeyword").exists());
        // Palavra-chave que vira menos de 3 caracteres após normalização ("*!" + "a").
        mvc.perform(post("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'X','amount':'1','dueDay':1,'paymentMethod':'ACCOUNT',"
                                + "'matchKeyword':'*!a'}")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void isolatesBillsBetweenUsers() throws Exception {
        String alice = registerUser();
        String bob = registerUser();
        String id = createBill(alice, json("{'name':'Luz','amount':'150','dueDay':20,'paymentMethod':'ACCOUNT'}"));

        mvc.perform(get("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/api/v1/bills/" + id).header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'X','amount':'1','dueDay':1,'paymentMethod':'ACCOUNT'}")))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/bills/" + id).header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound());
    }
}
