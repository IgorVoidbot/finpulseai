package com.finpulse.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "1.005, 1.00",   // HALF_EVEN: 0 é par → arredonda para baixo
            "1.015, 1.02",   // 1 é ímpar → arredonda para cima
            "1.025, 1.02",
            "-1.005, -1.00",
            "0, 0.00",
            "33.333333, 33.33",
            "9999999999999999.995, 10000000000000000.00"
    })
    void normalizesWithHalfEvenToScale2(String input, String expected) {
        BigDecimal result = Money.normalize(new BigDecimal(input));
        assertThat(result.scale()).isEqualTo(2);
        assertThat(result.toPlainString()).isEqualTo(expected);
    }

    @Test
    void divisionWithMathContextThenRoundsOnlyAtBoundary() {
        // R$ 100,00 / 3: intermediário em DECIMAL128, arredondamento só na fronteira.
        BigDecimal third = new BigDecimal("100.00").divide(new BigDecimal("3"), Money.MC);
        assertThat(Money.normalize(third)).isEqualByComparingTo("33.33");
        assertThat(Money.normalize(third.multiply(new BigDecimal("3")))).isEqualByComparingTo("100.00");
    }

    @Test
    void ofParsesCanonicalDecimalStrings() {
        assertThat(Money.of(" 12.5 ").toPlainString()).isEqualTo("12.50");
        assertThatThrownBy(() -> Money.of("12,50")).isInstanceOf(NumberFormatException.class);
    }

    @Test
    void zeroHasMonetaryScale() {
        assertThat(Money.ZERO.toPlainString()).isEqualTo("0.00");
    }

    @Test
    void nthRootGivesEquivalentMonthlyRate() {
        // 12% a.a. → (1,12)^(1/12) − 1 = 0,9488792934583...% a.m.
        BigDecimal monthly = Money.nthRoot(new BigDecimal("1.12"), 12).subtract(BigDecimal.ONE);
        assertThat(monthly.setScale(12, java.math.RoundingMode.HALF_EVEN)).isEqualByComparingTo("0.009488792935");
        // Volta: (1 + mensal)^12 = 1,12
        assertThat(BigDecimal.ONE.add(monthly).pow(12, Money.MC).setScale(20, java.math.RoundingMode.HALF_EVEN))
                .isEqualByComparingTo("1.12");
        assertThat(Money.nthRoot(new BigDecimal("1024"), 10).setScale(20, java.math.RoundingMode.HALF_EVEN))
                .isEqualByComparingTo("2");
        assertThat(Money.nthRoot(BigDecimal.ZERO, 12)).isEqualByComparingTo("0");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> Money.nthRoot(new BigDecimal("-1"), 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
