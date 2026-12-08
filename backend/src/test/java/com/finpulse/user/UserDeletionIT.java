package com.finpulse.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finpulse.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** DELETE /me (LGPD, PRD §7): exclusão completa, revogação imediata do JWT e isolamento entre usuários. */
class UserDeletionIT extends AbstractIntegrationTest {

    /** Tabelas globais: não pertencem a ninguém e não podem ser tocadas pela exclusão. */
    private static final List<String> GLOBAL_TABLES = List.of("asset_catalog", "market_snapshots");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtEncoder jwtEncoder;

    // ---------- helpers ----------

    private static UUID userId(String bearer) {
        String payload = bearer.substring("Bearer ".length()).split("\\.")[1];
        String json = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
        return UUID.fromString(JsonPath.read(json, "$.sub"));
    }

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'%s'}", email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    private void deleteMe(String bearer) throws Exception {
        mvc.perform(delete("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());
    }

    /** Tabelas do schema público com coluna user_id (descobertas no catálogo: pega tabelas futuras também). */
    private List<String> userOwnedTables() {
        return jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = 'public' AND column_name = 'user_id'
                ORDER BY table_name""", String.class);
    }

    /** Linhas do usuário em cada tabela que pertence a ele, mais os itens de aporte (ligados pelo aporte). */
    private Map<String, Integer> rowsOf(UUID userId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("users", jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, userId));
        for (String table : userOwnedTables()) {
            counts.put(table, jdbc.queryForObject(
                    "SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, userId));
        }
        counts.put("contribution_items", jdbc.queryForObject("""
                SELECT count(*) FROM contribution_items i JOIN contributions c ON c.id = i.contribution_id
                WHERE c.user_id = ?""", Integer.class, userId));
        return counts;
    }

    private Map<String, Integer> globalRows() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String table : GLOBAL_TABLES) {
            counts.put(table, jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class));
        }
        return counts;
    }

    /** Usuário com tudo: perfil, conta corrente, cartão, extrato importado, lançamento manual, regra aprendida,
     *  conta fixa, plano gerado e aporte (reserva + ação). */
    private String completeUser() throws Exception {
        stubMarket();
        String bearer = registerUser();
        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'4500.00','payday':5,'estimateGroceriesMonthly':'900.00'}")))
                .andExpect(status().isOk());
        String checking = createAccount(bearer, json("{'name':'Corrente','type':'CHECKING','balance':'3000.00'}"));
        createAccount(bearer, json("{'name':'Cartão','type':'CREDIT_CARD','closingDay':3,'dueDay':10}"));

        String csv = "Data;Descrição;Valor\n02/03/2026;PADARIA DO BAIRRO;-6,50\n03/03/2026;LOJA XPTO;-99,90\n";
        mvc.perform(multipart("/api/v1/imports")
                        .file(new MockMultipartFile("file", "extrato.csv", MediaType.TEXT_PLAIN_VALUE,
                                csv.getBytes(StandardCharsets.UTF_8)))
                        .param("accountId", checking)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-04','amount':'25.90',"
                                + "'direction':'EXPENSE','description':'Mercado Central'}", checking)))
                .andExpect(status().isCreated());
        String txList = mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("category", "UNCATEGORIZED"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String uncategorized = JsonPath.read(txList, "$.content[0].id");
        mvc.perform(patch("/api/v1/transactions/" + uncategorized + "/category")
                        .header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'category':'SHOPPING','learnRule':true}")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Energia','amount':'160.00','dueDay':20,'paymentMethod':'ACCOUNT'}")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/plan/today").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/contributions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'ticker':'TESOURO-SELIC','amount':'100.00'},"
                                + "{'ticker':'ITUB4','quantity':'2','unitPrice':'35.00'}]}")))
                .andExpect(status().isCreated());
        return bearer;
    }

    private String safeBalance(String bearer) throws Exception {
        String body = mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.availableBalance");
    }

    // ---------- exclusão ----------

    @Test
    void deletesFreshlyRegisteredUser() throws Exception {
        String bearer = registerUser();
        UUID id = userId(bearer);
        assertThat(rowsOf(id)).containsEntry("users", 1).containsEntry("financial_profiles", 1);

        deleteMe(bearer);

        assertThat(rowsOf(id)).allSatisfy((table, count) -> assertThat(count).as(table).isZero());
    }

    @Test
    void deletesCompleteUserFromEveryTableAndKeepsGlobalTables() throws Exception {
        String bearer = completeUser();
        UUID id = userId(bearer);
        Map<String, Integer> before = rowsOf(id);
        // Garante que o cenário de fato preencheu todas as tabelas do usuário.
        assertThat(before).allSatisfy((table, count) -> assertThat(count).as(table).isPositive());
        assertThat(before.keySet()).contains("financial_profiles", "accounts", "transactions", "import_batches",
                "recurring_bills", "categorization_rules", "portfolio_positions", "contributions",
                "contribution_items");
        Map<String, Integer> globalBefore = globalRows();
        assertThat(globalBefore.get("asset_catalog")).isPositive();
        assertThat(globalBefore.get("market_snapshots")).isPositive();

        deleteMe(bearer);

        assertThat(rowsOf(id)).allSatisfy((table, count) -> assertThat(count).as(table).isZero());
        assertThat(globalRows()).isEqualTo(globalBefore);
    }

    /** Trava para migrations futuras: toda FK que aponta para users apaga em cascata, e as globais não apontam. */
    @Test
    void everyForeignKeyToUsersCascadesAndGlobalTablesHaveNone() {
        List<Map<String, Object>> fks = jdbc.queryForList("""
                SELECT c.conrelid::regclass::text AS table_name, c.confdeltype::text AS on_delete
                FROM pg_constraint c
                WHERE c.contype = 'f' AND c.confrelid = 'users'::regclass""");
        assertThat(fks).isNotEmpty();
        assertThat(fks).allSatisfy(fk -> assertThat(fk.get("on_delete")).as(fk.get("table_name").toString())
                .isEqualTo("c"));
        assertThat(fks).extracting(fk -> fk.get("table_name")).doesNotContainAnyElementsOf(GLOBAL_TABLES);
        // Toda tabela com user_id tem a FK (senão a exclusão deixaria linhas órfãs).
        assertThat(fks).extracting(fk -> fk.get("table_name").toString())
                .containsAll(userOwnedTables());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(delete("/api/v1/me")).andExpect(status().isUnauthorized());
    }

    // ---------- revogação do JWT ----------

    @Test
    void everyTokenOfTheDeletedUserIsRejectedImmediatelyOnEveryProtectedEndpoint() throws Exception {
        String email = uniqueEmail();
        String first = registerUser(email);
        String second = login(email);
        String account = createChecking(first);
        mvc.perform(get("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, second)).andExpect(status().isOk());

        deleteMe(first);

        List<MockHttpServletRequestBuilder> endpoints = List.of(
                get("/api/v1/profile"),
                put("/api/v1/profile").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'1.00','payday':5}")),
                get("/api/v1/accounts"),
                post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Nova','type':'CHECKING','balance':'1.00'}")),
                get("/api/v1/transactions"),
                post("/api/v1/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-04','amount':'1.00',"
                                + "'direction':'EXPENSE','description':'x'}", account)),
                get("/api/v1/bills"),
                get("/api/v1/cashflow/safe-balance"),
                get("/api/v1/plan/today"),
                get("/api/v1/plan/simulation").param("monthlyContribution", "100.00"),
                post("/api/v1/contributions").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'ticker':'TESOURO-SELIC','amount':'10.00'}]}")),
                delete("/api/v1/me"));
        for (String bearer : List.of(first, second)) {
            for (MockHttpServletRequestBuilder endpoint : endpoints) {
                mvc.perform(endpoint.header(HttpHeaders.AUTHORIZATION, bearer))
                        .andExpect(status().isUnauthorized());
            }
        }
    }

    @Test
    void validlySignedTokenForUnknownOrMalformedSubjectIsRejected() throws Exception {
        for (String subject : List.of(UUID.randomUUID().toString(), "nao-e-um-uuid")) {
            Instant now = Instant.now();
            String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                    JwtClaimsSet.builder().issuer("finpulse").subject(subject).issuedAt(now)
                            .expiresAt(now.plus(5, ChronoUnit.MINUTES)).build())).getTokenValue();
            mvc.perform(get("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void sameEmailCanRegisterAgainAsANewEmptyUserAndOldTokenStaysRevoked() throws Exception {
        String email = uniqueEmail();
        String old = registerUser(email);
        createChecking(old);
        deleteMe(old);

        String fresh = registerUser(email);

        assertThat(userId(fresh)).isNotEqualTo(userId(old));
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, old))
                .andExpect(status().isUnauthorized());
    }

    // ---------- isolamento ----------

    @Test
    void deletingUserADoesNotTouchUserBDataTokenOrCache() throws Exception {
        String alice = completeUser();
        String bob = completeUser();
        UUID bobId = userId(bob);
        Map<String, Integer> bobBefore = rowsOf(bobId);
        String bobBalance = safeBalance(bob); // popula o cache do Bob

        // Muda o saldo do Bob direto no banco, sem evento: só o cache explica continuar vendo o valor antigo.
        jdbc.update("UPDATE accounts SET balance = balance + 1000 WHERE user_id = ? AND type = 'CHECKING'", bobId);

        deleteMe(alice);

        assertThat(rowsOf(bobId)).isEqualTo(bobBefore);
        assertThat(safeBalance(bob)).as("cache do Bob intacto").isEqualTo(bobBalance);
        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(3));
        mvc.perform(get("/api/v1/plan/today").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isUnauthorized());
    }
}
