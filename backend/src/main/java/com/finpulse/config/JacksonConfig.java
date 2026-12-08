package com.finpulse.config;

import java.math.BigDecimal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Valores decimais trafegam como string ("1234.56") para que nenhum cliente os leia como ponto flutuante
 * (PRD §6.2.1). Na entrada, só string: um número JSON é recusado com 400 (achado 5 da revisão do Codex, R-33),
 * porque o cliente que o serializou como número pode já ter perdido precisão (em JavaScript,
 * 9007199254740993.00 vira 9007199254740992) e a API gravaria o valor errado sem perceber. String vazia ou
 * "null" também são recusadas (antes viravam {@code null}): campo desconhecido vai como {@code null} JSON.
 *
 * <p>Este módulo vale para o JSON do Spring (MVC). Os clientes de mercado ({@code MarketHttp}) usam um mapper próprio,
 * porque a Brapi envia cotações como número.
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
        module.addDeserializer(BigDecimal.class, new ValueDeserializer<>() {
            @Override
            public BigDecimal deserialize(JsonParser p, DeserializationContext ctxt) {
                if (!p.hasToken(JsonToken.VALUE_STRING)) {
                    return (BigDecimal) ctxt.handleUnexpectedToken(BigDecimal.class, p);
                }
                String text = p.getString().trim();
                // Mesmo limite de tamanho do deserializador padrão do Jackson (1000 caracteres): sem ele, uma string
                // com milhões de dígitos faria a conversão custar caro antes do @Digits recusá-la.
                p.streamReadConstraints().validateFPLength(text.length());
                try {
                    return new BigDecimal(text);
                } catch (NumberFormatException e) {
                    return (BigDecimal) ctxt.handleWeirdStringValue(BigDecimal.class, text,
                            "valor decimal inválido");
                }
            }
        });
        return module;
    }
}
