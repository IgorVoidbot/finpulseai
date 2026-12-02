package com.finpulse.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class BrapiClientTest {

    private final List<Duration> sleeps = new ArrayList<>();
    private MockRestServiceServer server;

    private BrapiClient client(String token, int batchSize) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://brapi.dev");
        server = MockRestServiceServer.bindTo(builder).build();
        return new BrapiClient(builder.build(), token, batchSize, 3, Duration.ofMillis(300), sleeps::add);
    }

    private static String body(String... symbolPrice) {
        StringBuilder sb = new StringBuilder("{\"results\":[");
        for (int i = 0; i < symbolPrice.length; i += 2) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"symbol\":\"").append(symbolPrice[i]).append("\",\"regularMarketPrice\":")
                    .append(symbolPrice[i + 1])
                    .append(",\"regularMarketTime\":\"2026-03-10T20:07:00.000Z\",\"currency\":\"BRL\",\"logourl\":\"x\"}");
        }
        return sb.append("],\"requestedAt\":\"2026-03-10T20:10:00.000Z\",\"took\":\"5ms\"}").toString();
    }

    @Test
    void batchesTickersStripsFractionalSuffixAndSendsTokenInHeader() {
        BrapiClient c = client("meu-token", 2);
        server.expect(requestTo("https://brapi.dev/api/quote/PETR4,VALE3"))
                .andExpect(header("Authorization", "Bearer meu-token"))
                .andRespond(withSuccess(body("PETR4", "38.125", "VALE3", "61.40"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://brapi.dev/api/quote/BOVA11"))
                .andRespond(withSuccess(body("BOVA11", "131.9"), MediaType.APPLICATION_JSON));

        var quotes = c.fetch(List.of("petr4f", "VALE3", "BOVA11", "PETR4"));

        assertThat(quotes).containsOnlyKeys("PETR4", "VALE3", "BOVA11");
        // Preço lido do texto JSON sem float: 38.125 preservado exatamente.
        assertThat(quotes.get("PETR4").price().toPlainString()).isEqualTo("38.125");
        assertThat(quotes.get("PETR4").marketTime()).isEqualTo(Instant.parse("2026-03-10T20:07:00Z"));
        server.verify();
    }

    @Test
    void omitsAuthorizationWithoutToken() {
        BrapiClient c = client("  ", 10);
        server.expect(requestTo("https://brapi.dev/api/quote/ITUB4"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess(body("ITUB4", "35.00"), MediaType.APPLICATION_JSON));
        assertThat(c.fetch(List.of("ITUB4"))).containsKey("ITUB4");
    }

    @Test
    void retriesTransientErrorsWithExponentialBackoff() {
        BrapiClient c = client(null, 10);
        server.expect(requestTo("https://brapi.dev/api/quote/WEGE3")).andRespond(withServerError());
        server.expect(requestTo("https://brapi.dev/api/quote/WEGE3")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://brapi.dev/api/quote/WEGE3"))
                .andRespond(withSuccess(body("WEGE3", "52.10"), MediaType.APPLICATION_JSON));

        assertThat(c.fetch(List.of("WEGE3"))).containsKey("WEGE3");
        assertThat(sleeps).containsExactly(Duration.ofMillis(300), Duration.ofMillis(600));
    }

    @Test
    void givesUpAfterMaxAttemptsAndDoesNotRetryDefinitiveClientErrors() {
        BrapiClient c = client(null, 10);
        server.expect(times(3), requestTo("https://brapi.dev/api/quote/ABEV3")).andRespond(withServerError());
        assertThat(c.fetch(List.of("ABEV3"))).isEmpty();
        server.verify();

        BrapiClient c2 = client(null, 10);
        sleeps.clear();
        server.expect(times(1), requestTo("https://brapi.dev/api/quote/XXXX3")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThat(c2.fetch(List.of("XXXX3"))).isEmpty();
        assertThat(sleeps).isEmpty();
        server.verify();
    }

    @Test
    void ignoresInvalidPricesAndUnrequestedSymbols() {
        BrapiClient c = client(null, 10);
        server.expect(requestTo("https://brapi.dev/api/quote/TAEE11,KNRI11"))
                .andRespond(withSuccess(body("TAEE11", "0", "KNRI11", "null", "OUTRO3", "10.00"),
                        MediaType.APPLICATION_JSON));
        assertThat(c.fetch(List.of("TAEE11", "KNRI11"))).isEmpty();
    }

    @Test
    void normalizesTickers() {
        assertThat(BrapiClient.normalizeTicker(" petr4f ")).isEqualTo("PETR4");
        assertThat(BrapiClient.normalizeTicker("TAEE11F")).isEqualTo("TAEE11");
        assertThat(BrapiClient.normalizeTicker("BOVA11")).isEqualTo("BOVA11");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> BrapiClient.normalizeTicker("PETR4/../x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void batchRejectedFor4xxIsRetriedTickerByTickerToKeepAcceptedOnes() {
        // Comportamento real da Brapi sem token: lote com ticker não liberado → 401 MISSING_TOKEN no lote inteiro.
        BrapiClient c = client(null, 10);
        String missingToken = "{\"error\":true,\"message\":\"Token não fornecido\",\"code\":\"MISSING_TOKEN\"}";
        server.expect(requestTo("https://brapi.dev/api/quote/PETR4,BOVA11,VALE3"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body(missingToken).contentType(MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://brapi.dev/api/quote/PETR4"))
                .andRespond(withSuccess(body("PETR4", "41.79"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://brapi.dev/api/quote/BOVA11"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body(missingToken).contentType(MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://brapi.dev/api/quote/VALE3"))
                .andRespond(withSuccess(body("VALE3", "61.40"), MediaType.APPLICATION_JSON));

        assertThat(c.fetch(List.of("PETR4", "BOVA11", "VALE3"))).containsOnlyKeys("PETR4", "VALE3");
        assertThat(sleeps).isEmpty(); // 4xx definitivo não espera nem repete
        server.verify();
    }

    @Test
    void extractsBrapiErrorCodeWithoutLeakingBody() {
        assertThat(BrapiClient.errorCode("{\"error\":true,\"code\":\"MISSING_TOKEN\"}")).isEqualTo("MISSING_TOKEN");
        assertThat(BrapiClient.errorCode("<html>erro</html>")).isEqualTo("sem código");
        assertThat(BrapiClient.errorCode(null)).isEqualTo("sem código");
    }
}
