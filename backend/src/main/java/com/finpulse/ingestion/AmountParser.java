package com.finpulse.ingestion;

import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Converte valores textuais de extratos para {@link BigDecimal} sem passar por ponto flutuante.
 * Aceita "1.234,56", "1234.56", "-50,00", "50,00-", "(50,00)", "R$ 1.234,56", "+10".
 */
public final class AmountParser {

    private static final Pattern CANONICAL = Pattern.compile("\\d+(\\.\\d{1,2})?");

    private AmountParser() {
    }

    /**
     * @param raw                    texto do valor
     * @param decimalCommaPreferred  {@code true} para arquivos no padrão brasileiro: um único ponto seguido de
     *                               exatamente 3 dígitos é tratado como separador de milhar ("1.234" = 1234)
     * @throws IllegalArgumentException se o texto não for um valor válido com no máximo 2 casas decimais
     */
    public static BigDecimal parse(String raw, boolean decimalCommaPreferred) {
        if (raw == null) {
            throw new IllegalArgumentException("valor ausente");
        }
        String s = raw.replace("R$", "").replace(" ", "").replace(" ", "").strip();
        boolean negative = false;
        if (s.startsWith("(") && s.endsWith(")")) {
            negative = true;
            s = s.substring(1, s.length() - 1);
        }
        if (s.startsWith("-")) {
            negative = !negative;
            s = s.substring(1);
        } else if (s.startsWith("+")) {
            s = s.substring(1);
        } else if (s.endsWith("-")) {
            negative = !negative;
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty()) {
            throw new IllegalArgumentException("valor vazio");
        }

        String canonical = toCanonical(s, decimalCommaPreferred);
        if (!CANONICAL.matcher(canonical).matches()) {
            throw new IllegalArgumentException("valor inválido: " + raw);
        }
        BigDecimal value = Money.normalize(new BigDecimal(canonical));
        return negative ? value.negate() : value;
    }

    private static String toCanonical(String s, boolean decimalCommaPreferred) {
        int lastComma = s.lastIndexOf(',');
        int lastDot = s.lastIndexOf('.');
        if (lastComma >= 0 && lastDot >= 0) {
            // O separador que aparece por último é o decimal; o outro é de milhar.
            return lastComma > lastDot
                    ? s.replace(".", "").replace(',', '.')
                    : s.replace(",", "");
        }
        if (lastComma >= 0) {
            long commas = s.chars().filter(c -> c == ',').count();
            return commas == 1 ? s.replace(',', '.') : s.replace(",", "");
        }
        if (lastDot >= 0) {
            long dots = s.chars().filter(c -> c == '.').count();
            if (dots > 1) {
                return s.replace(".", "");
            }
            int decimals = s.length() - lastDot - 1;
            if (decimalCommaPreferred && decimals == 3) {
                return s.replace(".", "");
            }
        }
        return s;
    }
}
