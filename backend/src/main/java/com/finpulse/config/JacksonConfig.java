package com.finpulse.config;

import java.math.BigDecimal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Valores decimais trafegam como string ("1234.56") para que nenhum cliente os leia como ponto flutuante
 * (PRD §6.2.1). Na entrada, aceita string ou número JSON (ambos viram {@link BigDecimal} sem perda).
 */
@Configuration
public class JacksonConfig {

    @Bean
    JacksonModule decimalAsStringModule() {
        SimpleModule module = new SimpleModule("finpulse-decimal-as-string");
        module.addSerializer(BigDecimal.class, new ValueSerializer<>() {
            @Override
            public void serialize(BigDecimal value, JsonGenerator gen, SerializationContext ctxt) {
                gen.writeString(value.toPlainString());
            }
        });
        return module;
    }
}
