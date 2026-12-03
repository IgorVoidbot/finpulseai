package com.finpulse.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.finpulse.config.TimeConfig;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/** S6-03: lançamento manual ajusta o saldo da conta corrente/reserva e o Saldo Livre/plano na hora. */
class ManualBalanceIT extends AbstractIntegrationTest {

    /** Calculado depois de criar a conta, dentro do teste (a suíte pode cruzar a meia-noite). */
    private static String today() {
        return LocalDate.now(TimeConfig.BRAZIL).toString();
    }

    @BeforeEach
    void market() {
        stubMarket();
    }

    private String userWithProfile() throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'900.00',"
                                + "'estimateMealsMonthly':'0','estimateTransportMonthly':'0','estimateHealthMonthly':'0'}")))
                .andExpect(status().isOk());
        return bearer;
    }

    private void postEntry(String bearer, String accountId, String date, String amount, String direction) throws Exception {
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'%s','direction':'%s',"
                                + "'description':'Cinema shopping','category':'LEISURE'}", accountId, date, amount,
                                direction)))
                .andExpect(status().isCreated());
    }

    private BigDecimal balanceOf(String bearer, String accountId) throws Exception {
        String body = mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getContentAsString();
        List<String> found = JsonPath.read(body, "$[?(@.id == '" + accountId + "')].balance");
        return new BigDecimal(found.getFirst());
    }

    private String balanceAsOf(String bearer, String accountId) throws Exception {
        String body = mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getContentAsString();
        List<String> found = JsonPath.read(body, "$[?(@.id == '" + accountId + "')].balanceUpdatedAt");
        return found.getFirst();
    }

    private BigDecimal safeToInvest(String bearer) throws Exception {
        String body = mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new BigDecimal((String) JsonPath.read(body, "$.safeToInvest"));
    }

    private BigDecimal planSafeToInvest(String bearer) throws Exception {
        String body = mvc.perform(get("/api/v1/plan/today").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new BigDecimal((String) JsonPath.read(body, "$.safeBalance.safeToInvest"));
    }

    @Test
    void expenseAndIncomeOnCheckingUpdateBalanceSafeBalanceAndPlanImmediately() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        String asOf = balanceAsOf(bearer, checking);
        // Aquece o cache do Saldo Livre: a mudança precisa aparecer mesmo com cache.
        BigDecimal before = safeToInvest(bearer);
        assertThat(planSafeToInvest(bearer)).isEqualByComparingTo(before);

        postEntry(bearer, checking, today(), "35.00", "EXPENSE");
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("4965.00");
        assertThat(safeToInvest(bearer)).isEqualByComparingTo(before.subtract(new BigDecimal("35.00")));
        assertThat(planSafeToInvest(bearer)).isEqualByComparingTo(before.subtract(new BigDecimal("35.00")));

        postEntry(bearer, checking, today(), "100.00", "INCOME");
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("5065.00");
        assertThat(safeToInvest(bearer)).isEqualByComparingTo(before.add(new BigDecimal("65.00")));
        assertThat(planSafeToInvest(bearer)).isEqualByComparingTo(before.add(new BigDecimal("65.00")));

        // A data de confirmação do saldo não muda com lançamentos (é a referência do OFX e do aviso de saldo velho).
        assertThat(balanceAsOf(bearer, checking)).isEqualTo(asOf);
    }

    @Test
    void reserveIsAdjustedButCreditCardAndInvestmentAreNot() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        String reserve = createAccount(bearer, json("{'name':'Reserva','type':'RESERVE','balance':'1000.00'}"));
        String card = createAccount(bearer,
                json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':3,'dueDay':10}"));
        String investment = createAccount(bearer, json("{'name':'Corretora','type':'INVESTMENT','balance':'700.00'}"));

        postEntry(bearer, reserve, today(), "200.00", "EXPENSE");
        postEntry(bearer, card, today(), "80.00", "EXPENSE");
        postEntry(bearer, investment, today(), "50.00", "INCOME");

        assertThat(balanceOf(bearer, reserve)).isEqualByComparingTo("800.00");
        assertThat(balanceOf(bearer, card)).isEqualByComparingTo("0.00");
        assertThat(balanceOf(bearer, investment)).isEqualByComparingTo("700.00");
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("5000.00");
    }

    @Test
    void entryDatedBeforeTheBalanceConfirmationIsAlreadyInTheBalance() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        String yesterday = LocalDate.now(TimeConfig.BRAZIL).minusDays(1).toString();

        postEntry(bearer, checking, yesterday, "35.00", "EXPENSE");

        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("5000.00");
    }

    @Test
    void concurrentEntriesAreAllApplied() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'1000.00'}"));
        int n = 12;
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                calls.add(() -> mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json("{'accountId':'%s','occurredOn':'%s','amount':'1.50',"
                                        + "'direction':'EXPENSE','description':'Cafe','category':'LEISURE'}",
                                        checking, today())))
                        .andReturn().getResponse().getStatus());
            }
            for (Future<Integer> f : pool.invokeAll(calls)) {
                assertThat(f.get()).isEqualTo(201);
            }
        }
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("982.00");
    }

    @Test
    void cannotPostIntoAnotherUsersAccount() throws Exception {
        String owner = userWithProfile();
        String checking = createAccount(owner, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        String intruder = registerUser();
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, intruder)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'35.00','direction':'EXPENSE',"
                                + "'description':'Cinema','category':'LEISURE'}", checking, today())))
                .andExpect(status().isNotFound());
        assertThat(balanceOf(owner, checking)).isEqualByComparingTo("5000.00");
    }

    @Test
    void contributionAndManualEntriesRunningTogetherLoseNothing() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'1000.00'}"));
        String reserve = createAccount(bearer, json("{'name':'Reserva','type':'RESERVE','balance':'0.00'}"));
        String day = today();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json("{'accountId':'%s','occurredOn':'%s','amount':'1.50',"
                                        + "'direction':'EXPENSE','description':'Cafe','category':'LEISURE'}", checking, day)))
                        .andReturn().getResponse().getStatus());
                calls.add(() -> mvc.perform(post("/api/v1/contributions").header(HttpHeaders.AUTHORIZATION, bearer)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json("{'items':[{'ticker':'TESOURO-SELIC','amount':'10.00'}]}")))
                        .andReturn().getResponse().getStatus());
            }
            for (Future<Integer> f : pool.invokeAll(calls)) {
                assertThat(f.get()).isEqualTo(201);
            }
        }
        // 1000 − 8 × 1,50 − 8 × 10,00 = 908,00; a reserva recebe os 8 aportes.
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("908.00");
        assertThat(balanceOf(bearer, reserve)).isEqualByComparingTo("80.00");
    }

    @Test
    void contributionIsNotABalanceConfirmation() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'5000.00'}"));
        String asOf = balanceAsOf(bearer, checking);
        mvc.perform(post("/api/v1/contributions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'ticker':'TESOURO-SELIC','amount':'1000.00'}]}")))
                .andExpect(status().isCreated());
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("4000.00");
        assertThat(balanceAsOf(bearer, checking)).isEqualTo(asOf);

        // Gasto de hoje lançado depois do aporte continua descontando (o aporte não "confirmou" o saldo).
        postEntry(bearer, checking, today(), "200.00", "EXPENSE");
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("3800.00");
    }

    @Test
    void reserveEntryBeforeConfirmationIsNotAdjusted() throws Exception {
        String bearer = userWithProfile();
        String reserve = createAccount(bearer, json("{'name':'Reserva','type':'RESERVE','balance':'1000.00'}"));
        postEntry(bearer, reserve, LocalDate.now(TimeConfig.BRAZIL).minusDays(1).toString(), "100.00", "EXPENSE");
        assertThat(balanceOf(bearer, reserve)).isEqualByComparingTo("1000.00");
    }

    @Test
    void balanceLimitRejectsEntryAndRollsBackTheTransaction() throws Exception {
        String bearer = userWithProfile();
        String checking = createAccount(bearer,
                json("{'name':'Corrente','type':'CHECKING','balance':'99999999999999999.00'}"));
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'1.00','direction':'INCOME',"
                                + "'description':'Pix recebido','category':'OTHER'}", checking, today())))
                .andExpect(status().isUnprocessableContent());
        assertThat(balanceOf(bearer, checking)).isEqualByComparingTo("99999999999999999.00");
        String list = mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getContentAsString();
        assertThat((Integer) JsonPath.read(list, "$.totalElements")).isZero();
    }
}
