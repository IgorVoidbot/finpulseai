package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AmountParserTest {

    @ParameterizedTest(name = "BR \"{0}\" → {1}")
    @CsvSource(delimiter = '|', value = {
            "1.234,56     | 1234.56",
            "-1.234,56    | -1234.56",
            "50,00-       | -50.00",
            "(50,00)      | -50.00",
            "R$ 1.234,56  | 1234.56",
            "'R$ -0,01'   | -0.01",
            "+10          | 10.00",
            "1.234        | 1234.00",
            "1.234.567,8  | 1234567.80",
            "12,5         | 12.50",
            "12.50        | 12.50",
            "0,00         | 0.00"
    })
    void parsesBrazilianFormat(String raw, String expected) {
        assertThat(AmountParser.parse(raw, true).toPlainString()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "US \"{0}\" → {1}")
    @CsvSource(delimiter = '|', value = {
            "1,234.56  | 1234.56",
            "-50.00    | -50.00",
            "-12,30    | -12.30",
            "1234      | 1234.00"
    })
    void parsesDotDecimalFormat(String raw, String expected) {
        assertThat(AmountParser.parse(raw, false).toPlainString()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "abc", "12,345,67x", "1.2.3,4,5", "--5", "10.555"})
    void rejectsInvalid(String raw) {
        assertThatThrownBy(() -> AmountParser.parse(raw, false)).isInstanceOf(IllegalArgumentException.class);
    }

    @org.junit.jupiter.api.Test
    void singleDotWithThreeDecimalsIsRejectedWhenDotIsDecimalSeparator() {
        // Sem preferência por vírgula, "1.234" seria R$ 1,234 (3 casas) → ambíguo, rejeitado.
        assertThatThrownBy(() -> AmountParser.parse("1.234", false)).isInstanceOf(IllegalArgumentException.class);
    }

    @org.junit.jupiter.api.Test
    void rejectsNull() {
        assertThatThrownBy(() -> AmountParser.parse(null, true)).isInstanceOf(IllegalArgumentException.class);
    }
}
