package com.finpulse.shared.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * Trava de regressão do handler genérico (Exception.class → 500): os erros do Spring MVC continuam com o status
 * próprio (vêm do ResponseEntityExceptionHandler, mais específico).
 */
class ErrorStatusIT extends AbstractIntegrationTest {

    @Test
    void springMvcErrorsKeepTheirStatusesDespiteTheCatchAll() throws Exception {
        String bearer = registerUser();
        mvc.perform(get("/api/v1/nao-existe").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(put("/api/v1/accounts/nao-e-uuid").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'X','type':'CHECKING','balance':'1.00'}")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/transactions").param("page", "abc").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": "))
                .andExpect(status().isBadRequest());
    }
}
