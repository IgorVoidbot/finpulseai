package com.finpulse.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrityIT;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * M-09 (R-35): o cliente reenvia a mesma operação depois de um timeout (sem resposta), com a mesma chave
 * {@code Idempotency-Key} e o mesmo corpo. Pela regra proposta (RF-I11), o efeito acontece uma única vez. Hoje a
 * API não lê a chave, então os dois envios são aceitos e cada um aplica o efeito completo.
 */
class OperationRetryIT extends AbstractIntegrityIT {

    private static final String KEY = "Idempotency-Key";

    private ResultActions send(String bearer, String path, String key, String body) throws Exception {
        return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).header(KEY, key)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String sameDepositTwice(String bearer) throws Exception {
        String checking = checkingConfirmedAt(bearer, CONFIRMED);
        String key = UUID.randomUUID().toString();
        String body = json("{'accountId':'%s','occurredOn':'2026-04-01','amount':'100.00','direction':'INCOME',"
                + "'description':'Reembolso exemplo'}", checking);
        send(bearer, "/api/v1/transactions", key, body).andExpect(status().isCreated());
        // Reenvio após timeout simulado; status deliberadamente livre (201 hoje, replay da resposta original depois).
        send(bearer, "/api/v1/transactions", key, body);
        return checking;
    }

    private String sameContributionTwice(String bearer) throws Exception {
        String checking = createChecking(bearer);
        String key = UUID.randomUUID().toString();
        String body = json("{'contributionDate':'2026-04-01','items':[{'ticker':'TESOURO-SELIC','amount':'100.00'},"
                + "{'ticker':'ITUB4','quantity':'2','unitPrice':'35.00'}]}");
        send(bearer, "/api/v1/contributions", key, body).andExpect(status().isCreated());
        send(bearer, "/api/v1/contributions", key, body); // reenvio; status livre, como acima
        return checking;
    }

    private BigDecimal reserveBalanceOfOwner(String accountId) {
        return jdbc.queryForObject("select balance from accounts where type = 'RESERVE' and user_id = "
                + "(select user_id from accounts where id = ?)", BigDecimal.class, UUID.fromString(accountId));
    }

    private BigDecimal itub4QuantityOfOwner(String accountId) {
        return jdbc.queryForObject("select quantity from portfolio_positions where ticker = 'ITUB4' and user_id = "
                + "(select user_id from accounts where id = ?)", BigDecimal.class, UUID.fromString(accountId));
    }

    private int contributionsOfOwner(String accountId) {
        return jdbc.queryForObject("select count(*) from contributions where user_id = "
                + "(select user_id from accounts where id = ?)", Integer.class, UUID.fromString(accountId));
    }

    @Test
    void m09CharacterizesRetriedDepositAppliedTwice() throws Exception {
        String checking = sameDepositTwice(registerUser());
        assertThat(balance(checking)).isEqualByComparingTo("1700.00");
        assertThat(transactionCount(checking)).isEqualTo(2);
    }

    @Test
    @Disabled("R-35: reproduz defeito; habilitar na S7-13")
    void m09RetriedDepositAppliesOnce() throws Exception {
        String checking = sameDepositTwice(registerUser());
        assertThat(balance(checking)).isEqualByComparingTo("1600.00");
        assertThat(transactionCount(checking)).isEqualTo(1);
    }

    @Test
    void m09CharacterizesRetriedContributionAppliedTwice() throws Exception {
        String checking = sameContributionTwice(registerUser());
        assertThat(balance(checking)).isEqualByComparingTo("1160.00");
        assertThat(reserveBalanceOfOwner(checking)).isEqualByComparingTo("200.00");
        assertThat(itub4QuantityOfOwner(checking)).isEqualByComparingTo("4");
        assertThat(contributionsOfOwner(checking)).isEqualTo(2);
    }

    @Test
    @Disabled("R-35: reproduz defeito; habilitar na S7-13")
    void m09RetriedContributionAppliesOnce() throws Exception {
        String checking = sameContributionTwice(registerUser());
        assertThat(balance(checking)).isEqualByComparingTo("1330.00");
        assertThat(reserveBalanceOfOwner(checking)).isEqualByComparingTo("100.00");
        assertThat(itub4QuantityOfOwner(checking)).isEqualByComparingTo("2");
        assertThat(contributionsOfOwner(checking)).isEqualTo(1);
    }
}
