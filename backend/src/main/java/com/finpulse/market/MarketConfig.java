package com.finpulse.market;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(MarketProperties.class)
public class MarketConfig {

    @Bean
    BcbSgsClient bcbSgsClient(MarketProperties props) {
        var bcb = props.bcb();
        return new BcbSgsClient(MarketHttp.builder(bcb.baseUrl(), bcb.connectTimeout(), bcb.readTimeout()).build());
    }

    @Bean
    BrapiClient brapiClient(MarketProperties props) {
        var b = props.brapi();
        return new BrapiClient(MarketHttp.builder(b.baseUrl(), b.connectTimeout(), b.readTimeout()).build(),
                b.token(), b.batchSize(), b.maxAttempts(), b.backoff(), d -> Thread.sleep(d));
    }
}
