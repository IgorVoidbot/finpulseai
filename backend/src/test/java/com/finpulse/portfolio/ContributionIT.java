package com.finpulse.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ContributionIT extends AbstractIntegrationTest {

    @Autowired
    PortfolioPositionRepository positions;

    private String userWithChecking() throws Exception {
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'900.00'}")))
                .andExpect(status().isOk());
        createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'3000.00'}"));
        return bearer;
    }

    private ResultActions contribute(String bearer, String body) throws Exception {
        return mvc.perform(post("/api/v1/contributions").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String availableBalance(String bearer) throws Exception {
        String body = mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.availableBalance");
    }

    @Test
    void confirmsContributionDebitsCheckingFundsReserveAndInvalidatesSafeBalanceCache() throws Exception {
        String bearer = userWithChecking();
        assertThat(availableBalance(bearer)).isEqualTo("3000.00"); // popula o cache

        contribute(bearer, json("{'items':[{'ticker':'TESOURO-SELIC','amount':'100.00'},"
                + "{'ticker':'itub4','quantity':'2','unitPrice':'35.00'}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value("170.00"))
                .andExpect(jsonPath("$.fromAccountBalance").value("2830.00"))
                .andExpect(jsonPath("$.reserveBalance").value("100.00"))
                .andExpect(jsonPath("$.items[1].ticker").value("ITUB4"))
                .andExpect(jsonPath("$.items[1].amount").value("70.00"))
                .andExpect(jsonPath("$.items[1].assetClass").value("EQUITY"));

        // O evento após o commit invalidou o cache: o Saldo Livre já enxerga o débito.
        assertThat(availableBalance(bearer)).isEqualTo("2830.00");
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$[1].type").value("RESERVE"))
                .andExpect(jsonPath("$[1].name").value("Reserva de emergência"))
                .andExpect(jsonPath("$[1].balance").value("100.00"));

        contribute(bearer, json("{'items':[{'ticker':'ITUB4','quantity':'1','unitPrice':'36.00'},"
                + "{'ticker':'TESOURO-IPCA','amount':'50.00'}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reserveBalance").value("100.00"));
        assertThat(availableBalance(bearer)).isEqualTo("2744.00");
    }

    @Test
    void accumulatesPositions() throws Exception {
        String bearer = userWithChecking();
        contribute(bearer, json("{'items':[{'ticker':'KNRI11','quantity':'1','unitPrice':'160.00'}]}"))
                .andExpect(status().isCreated());
        contribute(bearer, json("{'items':[{'ticker':'KNRI11','quantity':'2','unitPrice':'158.50'}]}"))
                .andExpect(status().isCreated());
        // Sem endpoint de carteira ainda: confere direto no repositório (só posições deste usuário).
        var mine = positions.findAll().stream()
                .filter(p -> p.getTicker().equals("KNRI11") && p.getTotalCost().compareTo(new java.math.BigDecimal("477.00")) == 0)
                .toList();
        assertThat(mine).singleElement().satisfies(p -> assertThat(p.getQuantity()).isEqualByComparingTo("3"));
    }

    @Test
    void validatesItems() throws Exception {
        String bearer = userWithChecking();
        contribute(bearer, json("{'items':[{'ticker':'ITUB4','amount':'70.00'}]}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("quantidade")));
        contribute(bearer, json("{'items':[{'ticker':'TESOURO-SELIC'}]}"))
                .andExpect(status().isUnprocessableContent());
        contribute(bearer, json("{'items':[{'ticker':'GME','quantity':'1','unitPrice':'10'}]}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("fora do catálogo")));
        contribute(bearer, json("{'items':[{'ticker':'TESOURO-SELIC','amount':'1'},{'ticker':'tesouro-selic','amount':'2'}]}"))
                .andExpect(status().isUnprocessableContent());
        contribute(bearer, json("{'items':[{'ticker':'ITUB4','quantity':'1.5','unitPrice':'35.00'}]}"))
                .andExpect(status().isBadRequest());
        contribute(bearer, json("{'items':[]}")).andExpect(status().isBadRequest());
        contribute(bearer, json("{'contributionDate':'2999-01-01','items':[{'ticker':'TESOURO-SELIC','amount':'1'}]}"))
                .andExpect(status().isBadRequest());
        // Nada foi debitado.
        assertThat(availableBalance(bearer)).isEqualTo("3000.00");
    }

    @Test
    void fromAccountMustBeOwnCheckingAccount() throws Exception {
        String alice = userWithChecking();
        String bob = userWithChecking();
        String bobReserve = createAccount(bob, json("{'name':'R','type':'RESERVE','balance':'0'}"));
        String bobChecking = JsonPath.read(mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bob))
                .andReturn().getResponse().getContentAsString(), "$[0].id");

        contribute(alice, json("{'fromAccountId':'%s','items':[{'ticker':'TESOURO-SELIC','amount':'10'}]}", bobChecking))
                .andExpect(status().isNotFound());
        contribute(bob, json("{'fromAccountId':'%s','items':[{'ticker':'TESOURO-SELIC','amount':'10'}]}", bobReserve))
                .andExpect(status().isUnprocessableContent());
        contribute(alice, json("{'fromAccountId':'%s','items':[{'ticker':'TESOURO-SELIC','amount':'10'}]}",
                UUID.randomUUID())).andExpect(status().isNotFound());
    }
}
