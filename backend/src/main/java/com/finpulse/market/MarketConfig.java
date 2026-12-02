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
}
