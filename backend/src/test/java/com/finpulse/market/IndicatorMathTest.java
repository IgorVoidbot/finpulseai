package com.finpulse.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Valores esperados conferidos com Python {@code decimal} (precisão 34). */
class IndicatorMathTest {

    @Test
    void selicPercentToFraction() {
        assertThat(IndicatorMath.rate(IndicatorMath.percentToFraction(new BigDecimal("15.00"))))
                .isEqualByComparingTo("0.15000000");
    }

    @Test
    void cdiDailyIsAnnualizedWith252BusinessDays() {
        // (1 + 0,055131%)^252 − 1 = 14,899981% a.a.
        assertThat(IndicatorMath.annualizeDailyPercent(new BigDecimal("0.055131"))).isEqualByComparingTo("0.14899981");
        assertThat(IndicatorMath.annualizeDailyPercent(new BigDecimal("0.040168"))).isEqualByComparingTo("0.10650128");
        assertThat(IndicatorMath.annualizeDailyPercent(BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void ipcaAccumulatesTwelveMonthsIncludingDeflation() {
        var months = List.of("0.16", "0.13", "0.56", "0.43", "0.26", "0.24", "0.26", "-0.11", "0.48", "0.09",
                "0.18", "0.33").stream().map(BigDecimal::new).toList();
        // Produto composto (não soma simples: a soma daria 3,01%).
        assertThat(IndicatorMath.accumulateMonthlyPercents(months)).isEqualByComparingTo("0.03049974");
    }

    @Test
    void ipcaRequiresExactlyTwelveMonths() {
        assertThatThrownBy(() -> IndicatorMath.accumulateMonthlyPercents(List.of(BigDecimal.ONE)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
