package com.finpulse.market;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente da Brapi ({@code GET /api/quote/{t1,t2,...}}). Consulta em lote ({@code batchSize} tickers por
 * requisição), token no header {@code Authorization: Bearer} (nunca na URL, para não vazar em logs) e
 * retry com backoff exponencial para 5xx, 429 e falhas de rede. Preços lidos como {@link BigDecimal} direto do
 * texto JSON — sem passar por ponto flutuante.
 */
public class BrapiClient {

    /** Ticker do mercado fracionário (ex.: PETR4F): a cotação é a mesma do lote padrão (PETR4). */
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(BrapiClient.class);
    private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*\"([A-Z_]{1,40})\"");
    private static final Pattern VALID = Pattern.compile("^[A-Z0-9]{4,12}$");
    private static final Pattern FRACTIONAL = Pattern.compile("^([A-Z]{4}\\d{1,2})F$");

    public record RawQuote(String symbol, BigDecimal price, Instant marketTime) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Response(List<Result> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Result(String symbol, BigDecimal regularMarketPrice, Instant regularMarketTime) {
    }

    /** Pausa entre tentativas; injetável para testes não dormirem de verdade. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration d) throws InterruptedException;
    }

    private final RestClient http;
    private final String token;
    private final int batchSize;
    private final int maxAttempts;
    private final Duration backoff;
    private final Sleeper sleeper;

    public BrapiClient(RestClient http, String token, int batchSize, int maxAttempts, Duration backoff,
            Sleeper sleeper) {
        if (batchSize < 1 || maxAttempts < 1) {
            throw new IllegalArgumentException("batchSize e maxAttempts devem ser ≥ 1");
        }
        this.http = http;
        this.token = token == null || token.isBlank() ? null : token.strip();
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.backoff = backoff;
        this.sleeper = sleeper;
    }

    /** Remove o sufixo F do fracionário e valida o formato (só letras e dígitos: seguro para compor a URL). */
    public static String normalizeTicker(String ticker) {
        String t = ticker.strip().toUpperCase(java.util.Locale.ROOT);
        if (!VALID.matcher(t).matches()) {
            throw new IllegalArgumentException("ticker inválido: " + ticker);
        }
        var m = FRACTIONAL.matcher(t);
        return m.matches() ? m.group(1) : t;
    }

    /**
     * Cotações dos tickers pedidos (normalizados, sem F). Lotes que falham após todas as tentativas são omitidos
     * do resultado — o chamador decide o fallback.
     */
    public Map<String, RawQuote> fetch(Collection<String> tickers) {
        Set<String> unique = new LinkedHashSet<>();
        tickers.forEach(t -> unique.add(normalizeTicker(t)));
        List<String> all = new ArrayList<>(unique);
        Map<String, RawQuote> out = new LinkedHashMap<>();
        for (int i = 0; i < all.size(); i += batchSize) {
            List<String> batch = all.subList(i, Math.min(i + batchSize, all.size()));
            Attempt attempt = fetchBatchWithRetry(batch);
            if (attempt.clientError() && batch.size() > 1) {
                // Um ticker recusado (ex.: sem token só alguns são liberados) derruba o lote inteiro na Brapi:
                // refaz um a um para não perder os que seriam aceitos.
                for (String single : batch) {
                    collect(fetchBatchWithRetry(List.of(single)).response(), List.of(single), out);
                }
            } else {
                collect(attempt.response(), batch, out);
            }
        }
        return out;
    }

    private static void collect(Response response, List<String> batch, Map<String, RawQuote> out) {
        if (response == null || response.results() == null) {
            return;
        }
        for (Result r : response.results()) {
            if (r.symbol() == null || r.regularMarketPrice() == null || r.regularMarketPrice().signum() <= 0) {
                continue;
            }
            String symbol = normalizeTicker(r.symbol());
            if (batch.contains(symbol)) {
                out.put(symbol, new RawQuote(symbol, r.regularMarketPrice(), r.regularMarketTime()));
            }
        }
    }

    /** Resultado de uma tentativa: resposta (ou null) e se falhou com 4xx definitivo. */
    private record Attempt(Response response, boolean clientError) {
    }

    private Attempt fetchBatchWithRetry(List<String> batch) {
        String path = String.join(",", batch);
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return new Attempt(http.get()
                        // Vírgula literal (variáveis de template a codificariam como %2C); tickers já validados.
                        .uri(u -> u.path("/api/quote/" + path).build())
                        .headers(h -> {
                            if (token != null) {
                                h.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                            }
                        })
                        .retrieve()
                        .body(Response.class), false);
            } catch (HttpServerErrorException | ResourceAccessException e) {
                // transitório: tenta de novo
            } catch (HttpClientErrorException e) {
                if (e.getStatusCode().value() != 429) {
                    // 4xx definitivo (ticker inexistente, falta de token): não adianta repetir. Loga o motivo
                    // (código da Brapi, nunca o token) para quem opera o sistema.
                    log.warn("Brapi recusou {} ticker(s) com HTTP {} ({})", batch.size(), e.getStatusCode().value(),
                            errorCode(e.getResponseBodyAsString()));
                    return new Attempt(null, true);
                }
            } catch (RestClientException e) {
                log.warn("Brapi respondeu em formato inesperado: {}", e.getClass().getSimpleName());
                return new Attempt(null, false);
            }
            if (attempt < maxAttempts) {
                try {
                    sleeper.sleep(backoff.multipliedBy(1L << (attempt - 1)));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return new Attempt(null, false);
                }
            }
        }
        log.warn("Brapi indisponível após {} tentativa(s) para {} ticker(s)", maxAttempts, batch.size());
        return new Attempt(null, false);
    }

    /** Extrai o campo "code" do corpo de erro da Brapi (ex.: MISSING_TOKEN), sem depender de JSON válido. */
    static String errorCode(String body) {
        var m = ERROR_CODE.matcher(body == null ? "" : body);
        return m.find() ? m.group(1) : "sem código";
    }
}
