package com.finpulse.explain;

import com.finpulse.shared.money.Money;
import java.math.BigDecimal;

/**
 * Formatação determinística em pt-BR para os textos (feita sobre a string decimal, sem float e sem depender do
 * {@code Locale} da JVM, que usa espaço não separável).
 */
final class TextFormat {

    private TextFormat() {
    }

    /** {@code 1234.5} → {@code "R$ 1.234,50"}; {@code -10} → {@code "-R$ 10,00"}. */
    static String brl(BigDecimal value) {
        BigDecimal v = Money.normalize(value);
        String sign = v.signum() < 0 ? "-" : "";
        String plain = v.abs().toPlainString();
        int dot = plain.indexOf('.');
        return sign + "R$ " + groupThousands(plain.substring(0, dot)) + "," + plain.substring(dot + 1);
    }

    /**
     * Fração em percentual com até 1 casa (HALF_EVEN, só exibição): {@code 0.60} → {@code "60%"};
     * {@code 0.125} → {@code "12,5%"}; {@code 0.33333333} → {@code "33,3%"}.
     */
    static String percent(BigDecimal fraction) {
        BigDecimal p = fraction.movePointRight(2).setScale(1, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros();
        if (p.scale() < 0) {
            p = p.setScale(0);
        }
        return p.toPlainString().replace('.', ',') + "%";
    }

    /** Quantidade inteira de cotas: {@code 3.00000000} → {@code "3"}. */
    static String quantity(BigDecimal q) {
        BigDecimal s = q.stripTrailingZeros();
        if (s.scale() < 0) {
            s = s.setScale(0);
        }
        return s.toPlainString().replace('.', ',');
    }

    private static String groupThousands(String digits) {
        StringBuilder out = new StringBuilder();
        int first = digits.length() % 3 == 0 ? 3 : digits.length() % 3;
        out.append(digits, 0, first);
        for (int i = first; i < digits.length(); i += 3) {
            out.append('.').append(digits, i, i + 3);
        }
        return out.toString();
    }
}
