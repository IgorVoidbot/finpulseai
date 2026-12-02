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

    private static final BigDecimal ROOT_TOLERANCE = new BigDecimal("1E-30");

    /**
     * Raiz n-ésima por Newton em {@link #MC} (sem {@code Math.pow}/double). Usada para taxas equivalentes,
     * ex.: mensal = nthRoot(1 + anual, 12) − 1.
     *
     * @throws IllegalArgumentException para x &lt; 0 ou n &lt; 1
     */
    public static BigDecimal nthRoot(BigDecimal x, int n) {
        if (n < 1) {
            throw new IllegalArgumentException("n deve ser ≥ 1");
        }
        if (x.signum() < 0) {
            throw new IllegalArgumentException("raiz de número negativo");
        }
        if (x.signum() == 0 || n == 1) {
            return x;
        }
        BigDecimal nBig = BigDecimal.valueOf(n);
        BigDecimal nMinus1 = BigDecimal.valueOf(n - 1L);
        // Chute inicial: 1 + (x − 1)/n (taxas ficam perto de 1); para x grande, x/n.
        BigDecimal y = x.compareTo(BigDecimal.TEN) > 0 ? x.divide(nBig, MC)
                : BigDecimal.ONE.add(x.subtract(BigDecimal.ONE).divide(nBig, MC));
        for (int i = 0; i < 200; i++) {
            BigDecimal next = nMinus1.multiply(y, MC).add(x.divide(y.pow(n - 1, MC), MC), MC).divide(nBig, MC);
            if (next.subtract(y).abs().compareTo(ROOT_TOLERANCE) < 0) {
                return next;
            }
            y = next;
        }
        return y;
    }
}
