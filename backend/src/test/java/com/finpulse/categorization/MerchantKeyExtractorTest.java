package com.finpulse.categorization;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MerchantKeyExtractorTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', value = {
            "COMPRA CARTAO DEB PADARIA DO ZE 12 03 | PADARIA DO ZE",
            "PIX ENVIADO JOAO SILVA                | JOAO SILVA",
            "PAG BOLETO ACADEMIA FORCA TOTAL LTDA  | ACADEMIA FORCA TOTAL",
            "IFOOD RESTAURANTE 123                 | IFOOD RESTAURANTE"
    })
    void extractsMerchant(String normalized, String expected) {
        assertThat(MerchantKeyExtractor.extract(normalized)).contains(expected);
    }

    @Test
    void returnsEmptyWhenOnlyNoise() {
        assertThat(MerchantKeyExtractor.extract("PIX ENVIADO 123456")).isEmpty();
        assertThat(MerchantKeyExtractor.extract("")).isEmpty();
    }
}
