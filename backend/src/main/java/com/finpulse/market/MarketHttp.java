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
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory);
    }
}
