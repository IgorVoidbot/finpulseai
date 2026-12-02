package com.finpulse.explain;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textos-modelo da explicação, lidos de {@code explain/templates_pt_BR.properties} (UTF-8). Placeholders no formato
 * {@code {nome}} recebem valores já formatados: o template nunca calcula. Chave ausente ou placeholder sem valor é
 * erro de programação e lança exceção (coberto por teste).
 */
public final class ExplanationTemplates {

    public static final String DEFAULT_RESOURCE = "explain/templates_pt_BR.properties";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z]+)}");

    private final Properties texts;

    private ExplanationTemplates(Properties texts) {
        this.texts = texts;
    }

    public static ExplanationTemplates loadDefault() {
        return load(DEFAULT_RESOURCE);
    }

    public static ExplanationTemplates load(String resource) {
        Properties p = new Properties();
        try (InputStream in = ExplanationTemplates.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Templates não encontrados: " + resource);
            }
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new ExplanationTemplates(p);
    }

    public boolean has(String key) {
        return texts.containsKey(key);
    }

    public Set<String> keys() {
        return texts.stringPropertyNames();
    }

    public String text(String key) {
        String t = texts.getProperty(key);
        if (t == null) {
            throw new IllegalStateException("Template ausente: " + key);
        }
        return t;
    }

    public String render(String key, Map<String, String> values) {
        Matcher m = PLACEHOLDER.matcher(text(key));
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = values.get(m.group(1));
            if (v == null) {
                throw new IllegalStateException("Placeholder sem valor em " + key + ": " + m.group(1));
            }
            m.appendReplacement(out, Matcher.quoteReplacement(v));
        }
        m.appendTail(out);
        return out.toString();
    }
}
