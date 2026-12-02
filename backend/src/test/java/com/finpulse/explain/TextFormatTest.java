package com.finpulse.explain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TextFormatTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0|R$ 0,00",
        "0.005|R$ 0,00",
        "0.015|R$ 0,02",
        "7.5|R$ 7,50",
        "999.99|R$ 999,99",
        "1000|R$ 1.000,00",
        "1234.56|R$ 1.234,56",
        "123456.7|R$ 123.456,70",
        "1000000|R$ 1.000.000,00",
        "-10|-R$ 10,00",
        "-1234.5|-R$ 1.234,50"
    })
    void brl(String in, String expected) {
        assertThat(TextFormat.brl(new BigDecimal(in))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"0.60|60%", "0.25|25%", "0.125|12,5%", "1|100%", "0.00|0%", "0.1|10%", "0.33333333|33,3%", "0.66666667|66,7%", "0.12250000|12,2%"})
    void percent(String in, String expected) {
        assertThat(TextFormat.percent(new BigDecimal(in))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"3.00000000|3", "1|1", "10|10", "100.0|100"})
    void quantity(String in, String expected) {
        assertThat(TextFormat.quantity(new BigDecimal(in))).isEqualTo(expected);
    }
}
