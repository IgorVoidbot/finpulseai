package com.finpulse.market;

import java.time.Duration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Fábrica de {@link RestClient} com timeouts explícitos (nunca esperar indefinidamente por uma fonte externa). */
final class MarketHttp {

    private MarketHttp() {
    }

    static RestClient.Builder builder(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        // RestClient.builder() estático, de propósito: usa um JSON mapper próprio. O do contexto Spring recusa número
        // JSON em BigDecimal (JacksonConfig), e a Brapi envia cotações como número; o builder injetado quebraria
        // todas as cotações.
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory);
    }
}
