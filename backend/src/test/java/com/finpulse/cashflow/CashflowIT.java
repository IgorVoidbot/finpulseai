package com.finpulse.cashflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * O resultado depende da data real (feriados, dias até o salário). Por isso as asserções derivam os valores
 * esperados de {@code daysRemaining} e {@code nextPayday} devolvidos pela própria API. A matemática exata com
 * datas fixas está em {@code SafeToInvestEngineTest}.
 */
class CashflowIT extends AbstractIntegrationTest {

    private void completeProfile(String bearer) throws Exception {
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'900.00',"
                                + "'estimateMealsMonthly':'0','estimateTransportMonthly':'0',"
                                + "'estimateHealthMonthly':'0'}")))
                .andExpect(status().isOk());
    }

    private String safeBalanceJson(String bearer) throws Exception {
        return mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void requiresCompletedProfile() throws Exception {
        String bearer = registerUser();
        mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("dia do pagamento")));
    }

    @Test
    void computesFromEstimatesAndIgnoresReserveAccount() throws Exception {
        String bearer = registerUser();
        completeProfile(bearer);
        createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        createAccount(bearer, json("{'name':'Reserva','type':'RESERVE','balance':'10000.00'}"));

        String body = safeBalanceJson(bearer);
        int days = JsonPath.read(body, "$.daysRemaining");
        assertThat(days).isBetween(1, 31);
        assertThat(LocalDate.parse(JsonPath.read(body, "$.nextPayday"))).isAfter(LocalDate.parse(JsonPath.read(body, "$.today")));

        // V = 30,00/dia (900/30) × D; B = max(50,00; 10% de V); safe = 5000 − V − B
        BigDecimal v = new BigDecimal("30.00").multiply(BigDecimal.valueOf(days));
        BigDecimal b = new BigDecimal("50.00").max(v.multiply(new BigDecimal("0.10")).setScale(2));
        BigDecimal expectedSafe = new BigDecimal("5000.00").subtract(v).subtract(b);

        assertThat((String) JsonPath.read(body, "$.availableBalance")).isEqualTo("5000.00");
        assertThat((Integer) JsonPath.read(body, "$.balances.length()")).isEqualTo(1);
        assertThat(new BigDecimal((String) JsonPath.read(body, "$.essentialTotal"))).isEqualByComparingTo(v);
        assertThat(new BigDecimal((String) JsonPath.read(body, "$.safetyMargin"))).isEqualByComparingTo(b);
        assertThat(new BigDecimal((String) JsonPath.read(body, "$.safeToInvest"))).isEqualByComparingTo(expectedSafe);
        assertThat((String) JsonPath.read(body, "$.essentials[0].category")).isEqualTo("GROCERIES");
        assertThat((String) JsonPath.read(body, "$.essentials[0].basis")).isEqualTo("ESTIMATE");
        assertThat((String) JsonPath.read(body, "$.warnings[0].code")).isEqualTo("SHORT_HISTORY");
    }

    /**
     * PRD §12.2, teste (a) e (f), na API: com uma categoria essencial sem histórico nem estimativa, o Saldo Livre é
     * indeterminado (null, nunca zero nem o saldo inteiro) e o motivo identifica a categoria. Informada a estimativa
     * que falta, o valor volta a ser calculado. Antecipado da S7-10 em 10/12/2026 (critério I3; R-36).
     */
    @Test
    void unknownEssentialIsIndeterminateUntilItsEstimateIsSaved() throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'900.00',"
                                + "'estimateMealsMonthly':'0','estimateHealthMonthly':'0'}")))
                .andExpect(status().isOk());
        createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));

        String body = safeBalanceJson(bearer);
        assertThat((String) JsonPath.read(body, "$.status")).isEqualTo("INDETERMINATE");
        assertThat((Object) JsonPath.read(body, "$.safeToInvest")).isNull();
        assertThat((Object) JsonPath.read(body, "$.essentialTotal")).isNull();
        assertThat((Object) JsonPath.read(body, "$.safetyMargin")).isNull();
        assertThat((Object) JsonPath.read(body, "$.totalCommitments")).isNull();
        assertThat((String) JsonPath.read(body, "$.availableBalance")).isEqualTo("5000.00");
        assertThat((Integer) JsonPath.read(body, "$.reasons.length()")).isEqualTo(1);
        assertThat((String) JsonPath.read(body, "$.reasons[0].code")).isEqualTo("ESSENTIAL_WITHOUT_DATA");
        assertThat((String) JsonPath.read(body, "$.reasons[0].category")).isEqualTo("TRANSPORT");
        java.util.List<java.util.Map<String, Object>> transport =
                JsonPath.read(body, "$.essentials[?(@.category == 'TRANSPORT')]");
        assertThat(transport).singleElement().satisfies(item -> {
            assertThat(item).containsEntry("basis", "NO_DATA").containsEntry("projected", null);
        });

        completeProfile(bearer);
        String after = safeBalanceJson(bearer);
        assertThat((String) JsonPath.read(after, "$.status")).isEqualTo("COMPUTED");
        assertThat((Integer) JsonPath.read(after, "$.reasons.length()")).isZero();
        assertThat(new BigDecimal((String) JsonPath.read(after, "$.safeToInvest")).signum()).isPositive();
    }

    @Test
    void cacheIsInvalidatedOnWrites() throws Exception {
        String bearer = registerUser();
        completeProfile(bearer);
        String account = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));

        String first = safeBalanceJson(bearer);
        assertThat((String) JsonPath.read(first, "$.availableBalance")).isEqualTo("5000.00");

        // Confirmar o saldo invalida o cache. Contrato alterado na S7-12 (R-33): o saldo é confirmado pelo comando
        // explícito com a versão lida, não mais pelo PUT de metadados. A expectativa (6000,00) não mudou.
        int version = JsonPath.read(mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getContentAsString(), "$[0].version");
        mvc.perform(put("/api/v1/accounts/" + account + "/balance").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'balance':'6000.00','expectedVersion':%d}", version)))
                .andExpect(status().isOk());
        assertThat((String) JsonPath.read(safeBalanceJson(bearer), "$.availableBalance")).isEqualTo("6000.00");

        // Com salário no dia 5, o ciclo contém exatamente um dia 15, mesmo com antecipação bancária.
        mvc.perform(post("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Internet','amount':'100.00','dueDay':15,'paymentMethod':'ACCOUNT'}")))
                .andExpect(status().isCreated());
        String afterBill = safeBalanceJson(bearer);
        assertThat((String) JsonPath.read(afterBill, "$.billsTotal")).isEqualTo("100.00");
        assertThat((String) JsonPath.read(afterBill, "$.bills[0].name")).isEqualTo("Internet");

        // Lançamento manual também invalida: uma compra de 20 dias atrás cria histórico parcial (14–29 dias), e o
        // aviso troca de SHORT_HISTORY para PARTIAL_HISTORY. A média do mercado (10,00 em 20 dias = 0,50/dia) fica
        // abaixo da estimativa declarada (900,00/mês = 30,00/dia), então vale o piso da estimativa (R-04/R-38).
        // Expectativa alterada em 06/12/2026: antes afirmava basis PARTIAL_HISTORY, que era o próprio defeito R-04.
        String twentyDaysAgo = LocalDate.parse(JsonPath.read(first, "$.today")).minusDays(20).toString();
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'10','direction':'EXPENSE',"
                                + "'description':'PADARIA'}", account, twentyDaysAgo)))
                .andExpect(status().isCreated());
        String afterTx = safeBalanceJson(bearer);
        assertThat((String) JsonPath.read(afterTx, "$.availableBalance")).isEqualTo("6000.00");
        assertThat((String) JsonPath.read(afterTx, "$.essentials[0].basis")).isEqualTo("ESTIMATE");
        assertThat((String) JsonPath.read(afterTx, "$.essentials[0].dailyAverage")).isEqualTo("30.00");
        // D-07: a base da projeção sai na API (decimal como string) para a interface mostrar a conta.
        assertThat((String) JsonPath.read(afterTx, "$.essentials[0].baseAmount")).isEqualTo("900.00");
        assertThat((Integer) JsonPath.read(afterTx, "$.essentials[0].baseDays")).isEqualTo(30);
        assertThat(afterTx).contains("PARTIAL_HISTORY").doesNotContain("SHORT_HISTORY");
    }

    @Test
    void usersOnlySeeTheirOwnData() throws Exception {
        String alice = registerUser();
        completeProfile(alice);
        createAccount(alice, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        String bob = registerUser();
        completeProfile(bob);

        String bobBody = safeBalanceJson(bob);
        assertThat((String) JsonPath.read(bobBody, "$.availableBalance")).isEqualTo("0.00");
        assertThat(bobBody).contains("NO_CHECKING_ACCOUNT");
    }
}
