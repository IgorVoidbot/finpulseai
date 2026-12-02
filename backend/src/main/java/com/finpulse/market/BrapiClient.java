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
            Response response = fetchBatchWithRetry(batch);
            if (response == null || response.results() == null) {
                continue;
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
        return out;
    }

    private Response fetchBatchWithRetry(List<String> batch) {
        String path = String.join(",", batch);
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return http.get()
                        // Vírgula literal (variáveis de template a codificariam como %2C); tickers já validados.
                        .uri(u -> u.path("/api/quote/" + path).build())
                        .headers(h -> {
                            if (token != null) {
                                h.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                            }
                        })
                        .retrieve()
                        .body(Response.class);
            } catch (HttpServerErrorException | ResourceAccessException e) {
                // transitório: tenta de novo
            } catch (HttpClientErrorException e) {
                if (e.getStatusCode().value() != 429) {
                    return null; // 4xx definitivo (ticker inexistente, token inválido): não adianta repetir
                }
            } catch (RestClientException e) {
                return null; // corpo inesperado
            }
            if (attempt < maxAttempts) {
                try {
                    sleeper.sleep(backoff.multipliedBy(1L << (attempt - 1)));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
        return null;
    }
}
