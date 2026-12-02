package com.finpulse.shared.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Normaliza descrições de extrato para comparação: maiúsculas, sem acento, só letras/dígitos e espaço simples. */
public final class TextNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^A-Z0-9 ]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private TextNormalizer() {
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String noAccents = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        String upper = noAccents.toUpperCase(Locale.ROOT);
        String alnum = NON_ALNUM.matcher(upper).replaceAll(" ");
        return SPACES.matcher(alnum).replaceAll(" ").trim();
    }
}
