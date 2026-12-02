package com.finpulse.shared.money;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Regras únicas de precisão monetária do FinPulse (PRD §6.2.1).
 *
 * <ul>
 *   <li>Valores monetários persistidos e expostos: escala 2, {@link RoundingMode#HALF_EVEN}.</li>
 *   <li>Cálculos intermediários: {@link #MC} ({@code DECIMAL128}); arredonde só na fronteira com {@link #normalize}.</li>
 *   <li>Proibido {@code double}/{@code float} e {@code new BigDecimal(double)}.</li>
 * </ul>
 */
public final class Money {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    public static final MathContext MC = MathContext.DECIMAL128;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, ROUNDING);

    private Money() {
    }

    /** Converte uma string decimal canônica ("1234.56", "-0.5") para valor monetário de escala 2. */
    public static BigDecimal of(String decimal) {
        Objects.requireNonNull(decimal, "decimal");
        return normalize(new BigDecimal(decimal.trim()));
    }

    /** Arredonda para a escala monetária (fronteira de persistência/DTO). */
    public static BigDecimal normalize(BigDecimal value) {
        Objects.requireNonNull(value, "value");
        return value.setScale(SCALE, ROUNDING);
    }

    /** Valor normalizado ou {@code null}, para campos opcionais. */
    public static BigDecimal normalizeNullable(BigDecimal value) {
        return value == null ? null : normalize(value);
    }

    public static boolean isPositive(BigDecimal value) {
        return value.signum() > 0;
    }

    public static boolean isNegative(BigDecimal value) {
        return value.signum() < 0;
    }
}
