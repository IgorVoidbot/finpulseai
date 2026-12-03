package com.finpulse.market;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Integrações de mercado. Taxas de fallback não existem: sem fonte e sem snapshot, o dado fica indisponível
 * (nunca inventamos um número financeiro).
 */
@ConfigurationProperties(prefix = "finpulse.market")
public record MarketProperties(Bcb bcb, Brapi brapi) {

    public record Bcb(String baseUrl, Duration connectTimeout, Duration readTimeout, Duration cacheTtl) {
    }

    /**
     * @param token     BRAPI_TOKEN (opcional no plano gratuito para alguns tickers; enviado no header Authorization)
     * @param batchSize tickers por requisição (o plano gratuito da Brapi pode limitar a 1)
     */
    public record Brapi(String baseUrl, String token, int batchSize, int maxAttempts, Duration backoff,
            Duration connectTimeout, Duration readTimeout, Duration cacheTtl) {

        @Override
        public String toString() {
            // Nunca expõe o token (ex.: em logs de configuração ou mensagens de erro).
            return "Brapi[baseUrl=" + baseUrl + ", token=" + (token == null || token.isBlank() ? "<vazio>" : "<definido>")
                    + ", batchSize=" + batchSize + "]";
        }
    }
}
