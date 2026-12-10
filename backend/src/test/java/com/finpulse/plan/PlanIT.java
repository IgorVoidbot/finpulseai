package com.finpulse.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class PlanIT extends AbstractIntegrationTest {

    @BeforeEach
    void market() {
        stubMarket();
    }

    private String userWith(String checking, String reserve) throws Exception {
        return userWith(checking, reserve, "900.00");
    }

    private String userWith(String checking, String reserve, String groceriesMonthly) throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'%s',"
                                + "'estimateMealsMonthly':'0','estimateTransportMonthly':'0','estimateHealthMonthly':'0'}",
                                groceriesMonthly)))
                .andExpect(status().isOk());
        createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'%s'}", checking));
        if (reserve != null) {
            createAccount(bearer, json("{'name':'Reserva','type':'RESERVE','balance':'%s'}", reserve));
        }
        return bearer;
    }

    private String plan(String bearer, String query) throws Exception {
        return mvc.perform(get("/api/v1/plan/today" + query).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static BigDecimal dec(String body, String path) {
        return new BigDecimal((String) JsonPath.read(body, path));
    }

    /**
     * PRD §12.2, contrato do plano no estado INSUFFICIENT: sem plano, alocação nem projeção derivada do Saldo Livre;
     * só o estado e os motivos. Antecipado da S7-10 em 10/12/2026 (critério I3; R-36).
     */
    @Test
    void indeterminateSafeBalanceHasNoPlanAllocationOrProjection() throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5}")))
                .andExpect(status().isOk());
        createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'2000.00'}"));

        org.mockito.Mockito.clearInvocations(brapiClient, bcbSgsClient);
        String body = plan(bearer, "");
        // Nada derivado do Saldo Livre: nem cotações nem indicadores são consultados (revisão de 10/12/2026).
        org.mockito.Mockito.verifyNoInteractions(brapiClient, bcbSgsClient);
        assertThat((String) JsonPath.read(body, "$.safeBalance.status")).isEqualTo("INDETERMINATE");
        assertThat((Object) JsonPath.read(body, "$.safeBalance.safeToInvest")).isNull();
        assertThat((Integer) JsonPath.read(body, "$.safeBalance.reasons.length()")).isEqualTo(4);
        assertThat((Object) JsonPath.read(body, "$.plan")).isNull();
        assertThat((Object) JsonPath.read(body, "$.simulatedMonthlyContribution")).isNull();
        assertThat((Object) JsonPath.read(body, "$.projection")).isNull();
        assertThat((Object) JsonPath.read(body, "$.explanation")).isNull();
        assertThat((Object) JsonPath.read(body, "$.market")).isNull();
        assertThat((String) JsonPath.read(body, "$.disclaimer")).isNotBlank();
    }

    @Test
    void computedSafeBalanceKeepsThePlanAndReportsItsStatus() throws Exception {
        String body = plan(userWith("2000.00", null), "");
        assertThat((String) JsonPath.read(body, "$.safeBalance.status")).isEqualTo("COMPUTED");
        assertThat((Integer) JsonPath.read(body, "$.safeBalance.reasons.length()")).isZero();
        assertThat(dec(body, "$.plan.amount")).isEqualByComparingTo(dec(body, "$.safeBalance.safeToInvest"));
    }

    /** D-07 (09/12/2026, achado 7 do Codex): a meta da reserva não arredonda a média diária antes de × 30. */
    @Test
    void essentialMonthlyKeepsTheDeclaredEstimateExactly() throws Exception {
        String body = plan(userWith("2000.00", null, "100.00"), "");
        // 100,00 ÷ 30 × 30 = 100,00. Antes: 3,33 × 30 = 99,90 (meta da reserva 299,70 em vez de 300,00).
        assertThat(dec(body, "$.plan.essentialMonthly")).isEqualByComparingTo("100.00");
        assertThat(dec(body, "$.plan.reserveTarget")).isEqualByComparingTo("300.00");
    }

    @Test
    void incompleteReserveSendsEverythingToLiquidReserve() throws Exception {
        String body = plan(userWith("2000.00", null), "");

        // Meta da reserva = 900/mês (30,00/dia × 30) × 3 meses = 2.700; Saldo Livre < 2.700 → tudo na reserva.
        assertThat(dec(body, "$.plan.reserveTarget")).isEqualByComparingTo("2700.00");
        assertThat(dec(body, "$.plan.essentialMonthly")).isEqualByComparingTo("900.00");
        assertThat((List<String>) JsonPath.read(body, "$.plan.rules")).containsExactly("R1_RESERVE_FIRST");
        assertThat((String) JsonPath.read(body, "$.plan.items[0].ticker")).isEqualTo("TESOURO-SELIC");
        assertThat((Integer) JsonPath.read(body, "$.plan.items.length()")).isEqualTo(1);
        assertThat(dec(body, "$.plan.items[0].amount")).isEqualByComparingTo(dec(body, "$.safeBalance.safeToInvest"));
        assertThat((String) JsonPath.read(body, "$.plan.items[0].description")).contains("reserva de emergência");

        assertThat((Integer) JsonPath.read(body, "$.projection.horizons.length()")).isEqualTo(3);
        assertThat((String) JsonPath.read(body, "$.market.indicators.selic.value")).isEqualTo("0.15000000");
        assertThat((String) JsonPath.read(body, "$.disclaimer")).contains("Não é recomendação de investimento");

        // S5-01: explicação por templates em 3 blocos, preenchida com os valores do plano.
        assertThat((String) JsonPath.read(body, "$.explanation.source")).isEqualTo("TEMPLATE");
        assertThat((List<String>) JsonPath.read(body, "$.explanation.blocks[*].kind"))
                .containsExactly("WHY", "ITEMS", "RISKS");
        assertThat((String) JsonPath.read(body, "$.explanation.blocks[0].title")).isEqualTo("Por que este plano?");
        assertThat((String) JsonPath.read(body, "$.explanation.blocks[0].paragraphs[0]"))
                .contains("reserva de emergência ainda não está completa").contains("R$ 2.700,00")
                .contains("R$ 900,00 por mês");
        assertThat((String) JsonPath.read(body, "$.explanation.blocks[1].paragraphs[0]"))
                .contains("TESOURO-SELIC, exemplo");
    }

    @Test
    void completeReserveDiversifiesAndConservesEveryCent() throws Exception {
        String body = plan(userWith("20000.00", "5000.00"), "");

        assertThat((List<String>) JsonPath.read(body, "$.plan.rules")).contains("R2_TARGET_ALLOCATION")
                .doesNotContain("R1_RESERVE_FIRST");
        List<Map<String, Object>> items = JsonPath.read(body, "$.plan.items");
        assertThat(items).extracting(i -> i.get("assetClass")).doesNotContain("RESERVE_LIQUID");
        assertThat(items).extracting(i -> i.get("ticker")).contains("TESOURO-IPCA");
        BigDecimal sum = items.stream().map(i -> new BigDecimal((String) i.get("amount")))
                .reduce(BigDecimal.ZERO, BigDecimal::add).add(dec(body, "$.plan.leftover"));
        assertThat(sum).isEqualByComparingTo(dec(body, "$.plan.amount"));
        assertThat(dec(body, "$.plan.amount")).isEqualByComparingTo(dec(body, "$.safeBalance.safeToInvest"));
        assertThat((List<String>) JsonPath.read(body, "$.market.unavailableQuotes")).isEmpty();

        String why = String.join(" ", (List<String>) JsonPath.read(body, "$.explanation.blocks[0].paragraphs"));
        assertThat(why).contains("Com a reserva completa").contains("60% em renda fixa");
        String risks = String.join(" ", (List<String>) JsonPath.read(body, "$.explanation.blocks[2].paragraphs"));
        assertThat(risks).doesNotContain("Enquanto a reserva não estiver completa");
    }

    @Test
    void simulatorUsesRequestedMonthlyContribution() throws Exception {
        String bearer = userWith("2000.00", null);
        String body = plan(bearer, "?monthlyContribution=250");
        assertThat(dec(body, "$.simulatedMonthlyContribution")).isEqualByComparingTo("250.00");
        assertThat(dec(body, "$.projection.horizons[0].invested")).isEqualByComparingTo("3000.00");
        assertThat((Boolean) JsonPath.read(body, "$.projection.assumptions.savingsSelicRule")).isFalse();

        mvc.perform(get("/api/v1/plan/today?monthlyContribution=-1").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/plan/today?monthlyContribution=10.555").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void requiresAuthenticationAndProfile() throws Exception {
        mvc.perform(get("/api/v1/plan/today")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/plan/today").header(HttpHeaders.AUTHORIZATION, registerUser()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void lightweightSimulationDoesNotHitQuotesOrCashflow() throws Exception {
        String bearer = registerUser(); // nem perfil precisa: só indicadores + simulador
        org.mockito.Mockito.clearInvocations(brapiClient);
        String body = mvc.perform(get("/api/v1/plan/simulation?monthlyContribution=300")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(dec(body, "$.horizons[0].invested")).isEqualByComparingTo("3600.00");
        assertThat((Integer) JsonPath.read(body, "$.horizons.length()")).isEqualTo(3);
        assertThat((String) JsonPath.read(body, "$.horizons[2].equityBeforeTax.pessimistic.nominal")).isNotBlank();
        org.mockito.Mockito.verifyNoInteractions(brapiClient);

        mvc.perform(get("/api/v1/plan/simulation").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/plan/simulation?monthlyContribution=-5").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/plan/simulation?monthlyContribution=300")).andExpect(status().isUnauthorized());
    }
}
