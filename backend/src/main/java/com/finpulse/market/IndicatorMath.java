package com.finpulse.market;

import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Conversões das séries do BCB para taxas em FRAÇÃO (0.15 = 15%). Java puro, só BigDecimal.
 *
 * <ul>
 *   <li>Selic meta (SGS 432): % a.a. → fração.</li>
 *   <li>CDI (SGS 12): % a.d. → anualizado por 252 dias úteis: (1 + d)^252 − 1.</li>
 *   <li>IPCA (SGS 433): % a.m. → acumulado de 12 meses: Π(1 + m) − 1.</li>
 * </ul>
 */
public final class IndicatorMath {

    public static final int RATE_SCALE = 8;
    public static final int BUSINESS_DAYS_PER_YEAR = 252;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private IndicatorMath() {
    }

    public static BigDecimal percentToFraction(BigDecimal percent) {
        return percent.divide(HUNDRED, Money.MC);
    }

    public static BigDecimal annualizeDailyPercent(BigDecimal dailyPercent) {
        BigDecimal factor = BigDecimal.ONE.add(percentToFraction(dailyPercent)).pow(BUSINESS_DAYS_PER_YEAR, Money.MC);
        return rate(factor.subtract(BigDecimal.ONE));
    }

    public static BigDecimal accumulateMonthlyPercents(List<BigDecimal> monthlyPercents) {
        if (monthlyPercents.size() != 12) {
            throw new IllegalArgumentException("IPCA 12 meses exige exatamente 12 valores mensais");
        }
        BigDecimal factor = BigDecimal.ONE;
        for (BigDecimal m : monthlyPercents) {
            factor = factor.multiply(BigDecimal.ONE.add(percentToFraction(m)), Money.MC);
        }
        return rate(factor.subtract(BigDecimal.ONE));
    }

    /** Taxa na escala de persistência (NUMERIC(12,8)). */
    public static BigDecimal rate(BigDecimal fraction) {
        return fraction.setScale(RATE_SCALE, RoundingMode.HALF_EVEN);
    }
}
