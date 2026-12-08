package com.finpulse.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ProfileIT extends AbstractIntegrationTest {

    @Test
    void updatesProfileAndReturnsMoneyAsStrings() throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        // Entrada alterada em 08/12/2026 (achado 5 da revisão do Codex, R-33): o comentário dizia
                        // "aceita string ou número JSON" e enviava 900 como número. Decimal agora só como string (PRD
                        // §6.2); o número é recusado em AccountBalanceConfirmationIT.moneyMustBeAJsonStringNotANumber.
                        .content(json("{'netSalary':'4500.5','payday':5,'estimateGroceriesMonthly':'900',"
                                + "'estimateMealsMonthly':'300.00','reserveMonths':6,'safetyPercent':'0.15'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netSalary").value("4500.50"))
                .andExpect(jsonPath("$.payday").value(5))
                .andExpect(jsonPath("$.estimateGroceriesMonthly").value("900.00"))
                .andExpect(jsonPath("$.estimateTransportMonthly").doesNotExist())
                .andExpect(jsonPath("$.reserveMonths").value(6))
                .andExpect(jsonPath("$.safetyPercent").value("0.15000000"))
                .andExpect(jsonPath("$.safetyFloor").value("50.00"))
                .andExpect(jsonPath("$.onboardingComplete").value(true));
    }

    @Test
    void validatesProfile() throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'-1','payday':32,'reserveMonths':2,'safetyPercent':'1.5',"
                                + "'estimateMealsMonthly':'10.123'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.netSalary").exists())
                .andExpect(jsonPath("$.errors.payday").exists())
                .andExpect(jsonPath("$.errors.reserveMonths").exists())
                .andExpect(jsonPath("$.errors.safetyPercent").exists())
                .andExpect(jsonPath("$.errors.estimateMealsMonthly").exists());
    }

    @Test
    void targetAllocationDefaultsAndValidation() throws Exception {
        String bearer = registerUser();
        String base = "'netSalary':'3000','payday':5";
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{" + base + "}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetFixedIncome").value("0.60000000"))
                .andExpect(jsonPath("$.targetEquity").value("0.25000000"))
                .andExpect(jsonPath("$.targetReits").value("0.15000000"));

        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{" + base
                                + ",'targetFixedIncome':'0.5','targetEquity':'0.3','targetReits':'0.2'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetEquity").value("0.30000000"));

        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{" + base
                                + ",'targetFixedIncome':'0.5','targetEquity':'0.3','targetReits':'0.3'}")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("110%")));

        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{" + base + ",'targetEquity':'1'}")))
                .andExpect(status().isUnprocessableContent());
    }
}
