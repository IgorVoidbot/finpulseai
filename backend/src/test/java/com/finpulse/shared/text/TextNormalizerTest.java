package com.finpulse.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TextNormalizerTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Pão de Açúcar          | PAO DE ACUCAR",
            "PIX*PADARIA  São João  | PIX PADARIA SAO JOAO",
            "iFood *Restaurante-123 | IFOOD RESTAURANTE 123",
            "'   '                  | ''",
            "Farmácia/Drogaria      | FARMACIA DROGARIA"
    })
    void normalizes(String input, String expected) {
        assertThat(TextNormalizer.normalize(input)).isEqualTo(expected);
    }

    @org.junit.jupiter.api.Test
    void nullBecomesEmpty() {
        assertThat(TextNormalizer.normalize(null)).isEmpty();
    }
}
