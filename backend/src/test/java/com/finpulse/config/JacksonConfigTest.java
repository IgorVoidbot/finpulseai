package com.finpulse.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Contrato da entrada decimal (achado 5 da revisão do Codex, R-33, PRD §6.2.1): só string JSON. */
class JacksonConfigTest {

    record Body(BigDecimal value) {
    }

    private final JsonMapper mapper = JsonMapper.builder()
            .addModule(new JacksonConfig().decimalAsStringModule()).build();

    private BigDecimal read(String json) {
        return mapper.readValue(json, Body.class).value();
    }

    @Test
    void acceptsDecimalStringsExactly() {
        assertThat(read("{\"value\":\"9007199254740993.00\"}")).isEqualByComparingTo("9007199254740993.00");
        assertThat(read("{\"value\":\"  10.50 \"}")).isEqualByComparingTo("10.50");
        assertThat(read("{\"value\":\"-120.5\"}")).isEqualByComparingTo("-120.50");
        assertThat(read("{\"value\":\"1e3\"}")).isEqualByComparingTo("1000"); // como antes; o @Digits limita depois
        assertThat(read("{\"value\":null}")).isNull();
        assertThat(read("{}")).isNull();
    }

    @Test
    void rejectsNumbersAndInvalidText() {
        for (String json : new String[] {"{\"value\":9007199254740993.00}", "{\"value\":10}", "{\"value\":true}",
                "{\"value\":\"\"}", "{\"value\":\"   \"}", "{\"value\":\"null\"}", "{\"value\":\"NaN\"}",
                "{\"value\":\"10,50\"}", "{\"value\":[\"1\"]}"}) {
            assertThatThrownBy(() -> read(json)).as(json).isInstanceOf(JacksonException.class);
        }
    }

    @Test
    void rejectsOversizedNumberBeforeConverting() {
        // Limite de tamanho do deserializador padrão (1000 caracteres): evita conversão cara de milhões de dígitos.
        String huge = "9".repeat(5_000);
        assertThatThrownBy(() -> read("{\"value\":\"" + huge + "\"}")).isInstanceOf(JacksonException.class);
        assertThat(read("{\"value\":\"" + "9".repeat(900) + "\"}")).isNotNull();
    }
}
