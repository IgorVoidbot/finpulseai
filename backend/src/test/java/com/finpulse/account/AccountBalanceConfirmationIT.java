package com.finpulse.account;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.test.web.servlet.ResultActions;

/**
 * S7-12 (R-33, D-08): confirmar o saldo é um comando explícito que exige a versão observada. Se outro evento mudou
 * a conta depois da leitura (lançamento, aporte, importação, outra confirmação), a confirmação devolve 409 e não
 * grava nada; a pessoa relê e confirma de novo.
 */
class AccountBalanceConfirmationIT extends AbstractIntegrationTest {

    private record Snapshot(String balance, long version, String confirmedAt) {
    }

    private Snapshot read(String bearer, String id) throws Exception {
        String body = mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String path = "$[?(@.id == '" + id + "')]";
        return new Snapshot(JsonPath.<java.util.List<String>>read(body, path + ".balance").getFirst(),
                JsonPath.<java.util.List<Number>>read(body, path + ".version").getFirst().longValue(),
                JsonPath.<java.util.List<String>>read(body, path + ".balanceUpdatedAt").getFirst());
    }

    private ResultActions confirm(String bearer, String id, String balance, Object expectedVersion) throws Exception {
        return mvc.perform(put("/api/v1/accounts/" + id + "/balance").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("{'balance':'%s','expectedVersion':%s}", balance, expectedVersion)));
    }

    private void expense(String bearer, String id, String amount) throws Exception {
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'%s','amount':'%s','direction':'EXPENSE',"
                                + "'description':'Farmacia exemplo'}", id, java.time.LocalDate.now(
                                java.time.ZoneId.of("America/Sao_Paulo")), amount)))
                .andExpect(status().isCreated());
    }

    @Test
    void confirmsBalanceWithCurrentVersion() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer);
        Snapshot before = read(bearer, id);

        confirm(bearer, id, "2000.5", before.version())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("2000.50"))
                .andExpect(jsonPath("$.version").value((int) before.version() + 1));
        assertThat(read(bearer, id).balance()).isEqualTo("2000.50");
    }

    @Test
    void staleVersionAfterExpenseIsRejectedAndKeepsTheExpense() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer); // 1.500,00
        Snapshot formOpened = read(bearer, id);
        expense(bearer, id, "200.00"); // outra aba: 1.300,00

        confirm(bearer, id, "1500.00", formOpened.version())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("alterada")));
        Snapshot after = read(bearer, id);
        assertThat(after.balance()).isEqualTo("1300.00");
        assertThat(after.confirmedAt()).isEqualTo(formOpened.confirmedAt());
    }

    @Test
    void secondOfTwoConcurrentConfirmationsIsRejected() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer);
        long seen = read(bearer, id).version(); // as duas abas leem a mesma versão

        confirm(bearer, id, "1800.00", seen).andExpect(status().isOk());
        confirm(bearer, id, "1700.00", seen).andExpect(status().isConflict());
        assertThat(read(bearer, id).balance()).isEqualTo("1800.00");
    }

    @Test
    void validatesInputAndIsolatesUsers() throws Exception {
        String alice = registerUser();
        String bob = registerUser();
        String id = createChecking(alice);
        long version = read(alice, id).version();

        confirm(alice, id, "1.999", version).andExpect(status().isBadRequest()); // mais de 2 casas
        confirm(alice, id, "10.00", "null").andExpect(status().isBadRequest()); // versão obrigatória
        confirm(bob, id, "0.00", version).andExpect(status().isNotFound());
        assertThat(read(alice, id).balance()).isEqualTo("1500.00");
    }

    @Test
    void metadataEditFromStaleClientSendingBalanceIsRejectedAndChangesNothing() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer);
        Snapshot before = read(bearer, id);
        mvc.perform(put("/api/v1/accounts/" + id).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Principal','balance':'0.00'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.balance").value(org.hamcrest.Matchers.containsString("confirmação")));
        Snapshot after = read(bearer, id);
        assertThat(after).isEqualTo(before);
    }

    @Test
    void renamingAndChangingCardCycleNeverTouchBalanceOrConfirmation() throws Exception {
        String bearer = registerUser();
        String checking = createChecking(bearer);
        String card = createAccount(bearer, json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':3,'dueDay':10}"));
        Snapshot checkingBefore = read(bearer, checking);
        Snapshot cardBefore = read(bearer, card);

        mvc.perform(put("/api/v1/accounts/" + checking).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Principal'}")))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/accounts/" + card).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Cartão Novo','closingDay':25,'dueDay':5}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closingDay").value(25))
                .andExpect(jsonPath("$.dueDay").value(5));

        for (var pair : java.util.List.of(java.util.List.of(checkingBefore, read(bearer, checking)),
                java.util.List.of(cardBefore, read(bearer, card)))) {
            assertThat(pair.get(1).balance()).isEqualTo(pair.get(0).balance());
            assertThat(pair.get(1).confirmedAt()).isEqualTo(pair.get(0).confirmedAt());
            assertThat(pair.get(1).version()).isEqualTo(pair.get(0).version() + 1); // metadados também versionam
        }
    }

    @Test
    void renamingACardKeepsACycleChangedInAnotherTab() throws Exception {
        // Achado 3 da revisão do Codex (R-33, RF-I9): com o formulário aberto no vencimento 12, outra aba muda para 5;
        // a primeira só renomeia. Antes, o cliente reenviava dueDay=12 e o servidor gravava 12. Agora a edição envia
        // só os campos alterados, e o que não veio fica como está.
        String bearer = registerUser();
        String card = createAccount(bearer, json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':3,'dueDay':12}"));
        Snapshot before = read(bearer, card);
        mvc.perform(put("/api/v1/accounts/" + card).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'dueDay':5}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cartão"))
                .andExpect(jsonPath("$.closingDay").value(3))
                .andExpect(jsonPath("$.dueDay").value(5));
        mvc.perform(put("/api/v1/accounts/" + card).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Cartão Roxo'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cartão Roxo"))
                .andExpect(jsonPath("$.closingDay").value(3))
                .andExpect(jsonPath("$.dueDay").value(5));
        Snapshot after = read(bearer, card);
        assertThat(after.balance()).isEqualTo(before.balance());
        assertThat(after.confirmedAt()).isEqualTo(before.confirmedAt());

        // Edição parcial na conta de outra pessoa: 404, e nada muda.
        String intruder = registerUser();
        mvc.perform(put("/api/v1/accounts/" + card).header(HttpHeaders.AUTHORIZATION, intruder)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Invadido'}")))
                .andExpect(status().isNotFound());
        assertThat(read(bearer, card)).isEqualTo(after);
    }

    @Test
    void partialMetadataEditStillValidates() throws Exception {
        String bearer = registerUser();
        String checking = createChecking(bearer);
        String card = createAccount(bearer, json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':3,'dueDay':12}"));
        Snapshot before = read(bearer, checking);
        mvc.perform(put("/api/v1/accounts/" + checking).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'name':'   '}")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/accounts/" + checking).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'dueDay':5}")))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/accounts/" + card).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'dueDay':32}")))
                .andExpect(status().isBadRequest());
        assertThat(read(bearer, checking)).isEqualTo(before);
    }

    @Test
    void moneyMustBeAJsonStringNotANumber() throws Exception {
        // Achado 5 da revisão do Codex (R-33, PRD §6.2): um cliente JavaScript que serializa o saldo como número já
        // perdeu precisão antes de enviar (9007199254740993.00 vira 9007199254740992). A API recusa o número em vez
        // de gravar o valor errado; a string correspondente é gravada exata.
        String bearer = registerUser();
        String id = createChecking(bearer);
        Snapshot before = read(bearer, id);
        mvc.perform(put("/api/v1/accounts/" + id + "/balance").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"balance\":9007199254740993.00,\"expectedVersion\":" + before.version() + "}"))
                .andExpect(status().isBadRequest());
        assertThat(read(bearer, id)).isEqualTo(before);

        confirm(bearer, id, "9007199254740993.00", before.version())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("9007199254740993.00"));
        assertThat(read(bearer, id).balance()).isEqualTo("9007199254740993.00");

        // A regra vale para toda entrada decimal, não só para o saldo.
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-01','amount':10.5,'direction':'EXPENSE',"
                                + "'description':'Farmacia exemplo'}", id)))
                .andExpect(status().isBadRequest());
        Snapshot afterRejected = read(bearer, id);
        assertThat(afterRejected.balance()).isEqualTo("9007199254740993.00");
        assertThat(afterRejected.version()).isEqualTo(before.version() + 1); // só a confirmação aceita versionou
    }

    @Test
    void confirmingTheSameValueRenewsTheConfirmation() throws Exception {
        String bearer = registerUser();
        String id = createChecking(bearer);
        Snapshot before = read(bearer, id);
        confirm(bearer, id, "1500.00", before.version()).andExpect(status().isOk());
        Snapshot after = read(bearer, id);
        assertThat(after.balance()).isEqualTo("1500.00");
        assertThat(after.version()).isEqualTo(before.version() + 1);
        assertThat(java.time.Instant.parse(after.confirmedAt()))
                .isAfterOrEqualTo(java.time.Instant.parse(before.confirmedAt()));
    }
}
