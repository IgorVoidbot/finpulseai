package com.finpulse.explain;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.explain.ExplanationService.Outcome;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reescrita por LLM de ponta a ponta contra um servidor OpenAI-compatible falso (WireMock): cliente Spring AI real,
 * prompt, cache, cota, parser e guardrail. Zero chamada externa.
 */
class ExplanationServiceLlmTest {

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private static final String CHAT = ".*/chat/completions";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-10T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));

    private final UUID user = UUID.randomUUID();

    private static LlmExplainerProperties props(int quota, Duration timeout) {
        return new LlmExplainerProperties(true, api.baseUrl(), "chave-falsa-de-teste", "deepseek-chat", 0.2, 450,
                timeout, quota, Duration.ofHours(24), 100L, Duration.ofHours(1), 6, 1000, 2400, Duration.ofMinutes(2));
    }

    private static ExplanationService service(int quota) {
        return new ExplanationService(props(quota, Duration.ofSeconds(2)), CLOCK);
    }

    private static ExplainablePlan plan(String amount) {
        ExplainablePlan p = OutputGuardrailTest.plan();
        return new ExplainablePlan(new BigDecimal(amount), p.minContribution(), p.rules(), p.items(), p.leftover(),
                p.leftoverTicker(), p.accumulatingFor(), p.reserveTarget(), p.reserveBalance(), p.reserveGapAfter(),
                p.essentialMonthly(), p.reserveMonths(), p.targetFixedIncome(), p.targetEquity(), p.targetReits(),
                p.sectorCap(), p.maxAssetsPerContribution(), p.warnings());
    }

    private static final String GOOD = """
            {"why": ["Sua reserva já está completa. Por isso o valor foi dividido entre renda fixa (60%), ações e ETFs (25%) e fundos imobiliários (15%)."],
             "items": ["R$ 1.200,00 no Tesouro IPCA+ (TESOURO-IPCA, exemplo).", "3 cotas de BOVA11 (exemplo) a R$ 130,00 e 1 cota de HGLG11 (exemplo)."],
             "risks": ["Ações e fundos imobiliários oscilam; pense em 5 anos ou mais. A média de gastos usa menos de 30 dias de histórico."]}
            """;

    private static void reply(String content) {
        reply(content, "stop");
    }

    private static void reply(String content, String finish) {
        String body = JSON.writeValueAsString(java.util.Map.of(
                "id", "chatcmpl-1", "object", "chat.completion", "created", 1_700_000_000, "model", "deepseek-chat",
                "choices", List.of(java.util.Map.of("index", 0, "finish_reason", finish,
                        "message", java.util.Map.of("role", "assistant", "content", content))),
                "usage", java.util.Map.of("prompt_tokens", 10, "completion_tokens", 10, "total_tokens", 20)));
        api.stubFor(post(urlPathMatching(CHAT)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody(body)));
    }

    private static int calls() {
        return api.findAll(postRequestedFor(urlPathMatching(CHAT))).size();
    }

    // ---------- sucesso e contrato da requisição ----------

    @Test
    void approvedRewriteComesFromLlmWithFixedTitles() {
        reply(GOOD);
        Outcome o = service(10).explainWithOutcome(user, plan("2000.00"));

        assertThat(o.fallback()).isEmpty();
        assertThat(o.explanation().source()).isEqualTo(Explanation.Source.LLM);
        assertThat(o.explanation().blocks()).extracting(Explanation.Block::title)
                .containsExactly("Por que este plano?", "O que cada item faz na prática?", "Riscos e liquidez");
        assertThat(o.explanation().blocks().get(1).paragraphs()).hasSize(2);
        assertThat(calls()).isEqualTo(1);
    }

    @Test
    void requestHonorsTheContractAndCarriesNoPii() throws Exception {
        reply(GOOD);
        service(10).explain(user, plan("2000.00"));

        api.verify(postRequestedFor(urlPathMatching(CHAT))
                .withHeader("Authorization", equalTo("Bearer chave-falsa-de-teste"))
                .withRequestBody(matchingJsonPath("$.model", equalTo("deepseek-chat")))
                .withRequestBody(matchingJsonPath("$.temperature", equalTo("0.2")))
                .withRequestBody(matchingJsonPath("$.max_tokens", equalTo("450")))
                .withRequestBody(matchingJsonPath("$.response_format.type", equalTo("json_object")))
                .withRequestBody(matchingJsonPath("$.messages[0].role", equalTo("system")))
                .withRequestBody(matchingJsonPath("$.messages[1].role", equalTo("user"))));

        LoggedRequest req = api.findAll(postRequestedFor(urlPathMatching(CHAT))).getFirst();
        var body = JSON.readTree(req.getBodyAsString());
        String system = body.get("messages").get(0).get("content").asString();
        String userPrompt = body.get("messages").get(1).get("content").asString();
        assertThat(system).isEqualTo(new LlmPrompt().system()).contains("JSON");
        assertThat(userPrompt).doesNotContain(user.toString()).contains("\"plano\"").contains("\"textoBase\"")
                .contains("2000.00");
        assertThat(body.has("stream") && body.get("stream").asBoolean()).isFalse();
    }

    // ---------- cache e cota ----------

    @Test
    void cacheHitDoesNotCallAgainNorSpendQuota() {
        reply(GOOD);
        ExplanationService s = service(1);
        assertThat(s.explainWithOutcome(user, plan("2000.00")).explanation().source())
                .isEqualTo(Explanation.Source.LLM);
        // Mesma explicação aprovada, mesmo com a cota (1) já usada — e para outro usuário também (plano anônimo).
        assertThat(s.explainWithOutcome(user, plan("2000.00")).explanation().source())
                .isEqualTo(Explanation.Source.LLM);
        assertThat(s.explainWithOutcome(UUID.randomUUID(), plan("2000.00")).explanation().source())
                .isEqualTo(Explanation.Source.LLM);
        assertThat(calls()).isEqualTo(1);
    }

    @Test
    void quotaExceededFallsBackSilentlyWithoutCalling() {
        reply(GOOD);
        ExplanationService s = service(2);
        s.explain(user, plan("2000.00"));
        s.explain(user, plan("2000.01"));
        Outcome third = s.explainWithOutcome(user, plan("2000.02"));

        assertThat(third.fallback()).contains(FallbackReason.QUOTA_EXCEEDED);
        assertThat(third.explanation().source()).isEqualTo(Explanation.Source.TEMPLATE);
        assertThat(calls()).isEqualTo(2);
        // A cota é por usuário.
        assertThat(s.explainWithOutcome(UUID.randomUUID(), plan("2000.02")).fallback()).isEmpty();
    }

    @Test
    void userDeletionDropsOnlyThatUsersQuota() {
        reply(GOOD);
        ExplanationService s = service(5);
        UUID other = UUID.randomUUID();
        s.explain(user, plan("2000.00"));
        s.explain(user, plan("2000.01"));
        s.explain(other, plan("2000.02"));
        assertThat(s.quotaUsedToday(user)).isEqualTo(2);
        assertThat(s.quotaUsedToday(other)).isEqualTo(1);

        s.onUserDeleted(new com.finpulse.shared.event.UserDeleted(user));

        assertThat(s.quotaUsedToday(user)).isZero();
        assertThat(s.quotaUsedToday(other)).isEqualTo(1);
    }

    @Test
    void quotaResetsTheNextDay() {
        reply(GOOD);
        MutableClock clock = new MutableClock(CLOCK.instant());
        var s = new ExplanationService(props(1, Duration.ofSeconds(2)), clock);
        s.explain(user, plan("2000.00"));
        assertThat(s.explainWithOutcome(user, plan("2000.01")).fallback()).contains(FallbackReason.QUOTA_EXCEEDED);
        clock.advance(Duration.ofDays(1));
        assertThat(s.explainWithOutcome(user, plan("2000.01")).fallback()).isEmpty();
        assertThat(calls()).isEqualTo(2);
    }

    /** Relógio de teste que avança manualmente (a cota é por dia no fuso de Brasília). */
    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return CLOCK.getZone();
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    // ---------- falhas de chamada ----------

    @Test
    void timeoutFallsBackToTemplate() {
        api.stubFor(post(urlPathMatching(CHAT)).willReturn(aResponse().withStatus(200).withFixedDelay(3_000)
                .withHeader("Content-Type", "application/json").withBody("{}")));
        ExplanationService s = new ExplanationService(props(10, Duration.ofMillis(500)), CLOCK);
        Outcome o = s.explainWithOutcome(user, plan("2000.00"));
        assertThat(o.fallback()).contains(FallbackReason.TIMEOUT);
        assertThat(o.explanation().source()).isEqualTo(Explanation.Source.TEMPLATE);
        assertThat(calls()).isEqualTo(1); // sem retry
    }

    @ParameterizedTest
    @CsvSource({"500", "503", "429", "401"})
    void httpErrorFallsBackWithoutRetry(int status) {
        api.stubFor(post(urlPathMatching(CHAT)).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/json").withBody("{\"error\":{\"message\":\"x\"}}")));
        Outcome o = service(10).explainWithOutcome(user, plan("2000.00"));
        assertThat(o.fallback()).contains(FallbackReason.HTTP_ERROR);
        assertThat(o.explanation().source()).isEqualTo(Explanation.Source.TEMPLATE);
        assertThat(calls()).isEqualTo(1);
    }

    @Test
    void transientErrorOpensCircuitThenRetriesAfterIt() {
        api.stubFor(post(urlPathMatching(CHAT)).willReturn(aResponse().withStatus(503)));
        MutableClock clock = new MutableClock(CLOCK.instant());
        var s = new ExplanationService(props(10, Duration.ofSeconds(2)), clock);
        assertThat(s.explainWithOutcome(user, plan("2000.00")).fallback()).contains(FallbackReason.HTTP_ERROR);

        // Disjuntor aberto: nem chama (outro plano, outro usuário), e não gasta cota.
        assertThat(s.explainWithOutcome(UUID.randomUUID(), plan("2000.01")).fallback())
                .contains(FallbackReason.CIRCUIT_OPEN);
        assertThat(calls()).isEqualTo(1);

        // Passado o tempo, tenta de novo; falha transitória não ficou no cache como rejeição.
        clock.advance(Duration.ofMinutes(3));
        reply(GOOD);
        assertThat(s.explainWithOutcome(user, plan("2000.00")).explanation().source())
                .isEqualTo(Explanation.Source.LLM);
        assertThat(calls()).isEqualTo(2);
    }

    @Test
    void timeoutAlsoOpensCircuit() {
        api.stubFor(post(urlPathMatching(CHAT)).willReturn(aResponse().withStatus(200).withFixedDelay(2_000)
                .withHeader("Content-Type", "application/json").withBody("{}")));
        var s = new ExplanationService(props(10, Duration.ofMillis(300)), CLOCK);
        assertThat(s.explainWithOutcome(user, plan("2000.00")).fallback()).contains(FallbackReason.TIMEOUT);
        assertThat(s.explainWithOutcome(user, plan("2000.01")).fallback()).contains(FallbackReason.CIRCUIT_OPEN);
        assertThat(calls()).isEqualTo(1);
    }

    // ---------- respostas rejeitadas ----------

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "isto não é JSON|INVALID_JSON",
        "{\"why\":[\"a\"],\"items\":[\"b\"]}|INVALID_JSON",
        "{\"why\":[\"\"],\"items\":[\"b\"],\"risks\":[\"c\"]}|GUARDRAIL_EMPTY",
        "{\"why\":[\"Rende 12% ao ano.\"],\"items\":[\"b\"],\"risks\":[\"c\"]}|GUARDRAIL_NUMBER",
        "{\"why\":[\"Pode render R$ 5.000,00.\"],\"items\":[\"b\"],\"risks\":[\"c\"]}|GUARDRAIL_NUMBER",
        "{\"why\":[\"a\"],\"items\":[\"Prefira PETR4.\"],\"risks\":[\"c\"]}|GUARDRAIL_TICKER",
        "{\"why\":[\"a\"],\"items\":[\"b\"],\"risks\":[\"Investimento sem risco.\"]}|GUARDRAIL_PHRASE",
        "{\"why\":[\"a\"],\"items\":[\"b\"],\"risks\":[\"Recomendo comprar.\"]}|GUARDRAIL_PHRASE",
        "{\"why\":[\"Ações podem subir 25% por ano.\"],\"items\":[\"b\"],\"risks\":[\"c\"]}|GUARDRAIL_PHRASE",
        "{\"why\":[\"a\"],\"items\":[\"Prefira AAPL.\"],\"risks\":[\"c\"]}|GUARDRAIL_TICKER"
    })
    void rejectedRewriteFallsBackToTemplate(String content, FallbackReason expected) {
        reply(content);
        Outcome o = service(10).explainWithOutcome(user, plan("2000.00"));
        assertThat(o.fallback()).contains(expected);
        assertThat(o.explanation().source()).isEqualTo(Explanation.Source.TEMPLATE);
        assertThat(o.explanation()).isEqualTo(new TemplateExplainer().explain(plan("2000.00")));
    }

    @Test
    void tooLongRewriteIsRejected() {
        String longText = "texto ".repeat(200);
        reply("{\"why\":[\"" + longText + "\"],\"items\":[\"b\"],\"risks\":[\"c\"]}");
        assertThat(service(10).explainWithOutcome(user, plan("2000.00")).fallback())
                .contains(FallbackReason.GUARDRAIL_LENGTH);
    }

    @Test
    void truncatedResponseIsRejected() {
        reply("{\"why\":[\"Sua reserva", "length");
        assertThat(service(10).explainWithOutcome(user, plan("2000.00")).fallback())
                .contains(FallbackReason.TRUNCATED);
    }

    @Test
    void rejectionIsCachedSoTheSamePlanDoesNotSpendQuotaAgain() {
        reply("{\"why\":[\"Rende 12% ao ano.\"],\"items\":[\"b\"],\"risks\":[\"c\"]}");
        ExplanationService s = service(10);
        s.explain(user, plan("2000.00"));
        Outcome again = s.explainWithOutcome(user, plan("2000.00"));
        assertThat(again.fallback()).contains(FallbackReason.CACHED_REJECTION);
        assertThat(calls()).isEqualTo(1);
    }

    // ---------- desligado ----------

    @Test
    void disabledOrWithoutKeyNeverCalls() {
        reply(GOOD);
        var disabled = new ExplanationService(LlmExplainerProperties.disabled(), CLOCK);
        var noKey = new ExplanationService(new LlmExplainerProperties(true, api.baseUrl(), " ", null, null, null,
                null, null, null, null, null, null, null, null, null), CLOCK);
        for (ExplanationService s : List.of(disabled, noKey)) {
            Outcome o = s.explainWithOutcome(user, plan("2000.00"));
            assertThat(o.explanation().source()).isEqualTo(Explanation.Source.TEMPLATE);
            assertThat(o.fallback()).isEmpty();
        }
        assertThat(calls()).isZero();
    }

    @Test
    void propertiesNeverPrintTheKey() {
        assertThat(props(10, Duration.ofSeconds(1)).toString()).doesNotContain("chave-falsa-de-teste");
    }
}
