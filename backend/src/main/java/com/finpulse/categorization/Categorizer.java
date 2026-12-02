package com.finpulse.categorization;

import com.finpulse.transaction.CategorySource;
import com.finpulse.transaction.TransactionCategory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Categorizador por regras (Java puro, sem Spring). Correspondência por palavra inteira sobre a descrição
 * normalizada; regras do usuário têm prioridade sobre as padrão; entre regras do mesmo nível vence a
 * palavra-chave mais longa (mais específica).
 */
public final class Categorizer {

    public record Rule(String keyword, TransactionCategory category) {
        public Rule {
            Objects.requireNonNull(keyword);
            Objects.requireNonNull(category);
        }
    }

    public record Result(TransactionCategory category, CategorySource source) {
    }

    private static final Result NONE = new Result(TransactionCategory.UNCATEGORIZED, CategorySource.NONE);

    private final List<Rule> defaultRules;

    public Categorizer(List<Rule> defaultRules) {
        this.defaultRules = sortedBySpecificity(defaultRules);
    }

    /** Carrega as regras padrão de {@code categorization/default-rules.txt}. */
    public static Categorizer withDefaultRules() {
        return new Categorizer(loadDefaultRules());
    }

    /**
     * @param normalizedDescription descrição já normalizada por {@code TextNormalizer}
     * @param amount                valor assinado (INCOME só casa com valores positivos)
     * @param userRules             regras do usuário (podem vir em qualquer ordem)
     */
    public Result categorize(String normalizedDescription, BigDecimal amount, Collection<Rule> userRules) {
        String haystack = " " + normalizedDescription + " ";
        Rule userMatch = firstMatch(sortedBySpecificity(userRules), haystack, amount);
        if (userMatch != null) {
            return new Result(userMatch.category(), CategorySource.USER_RULE);
        }
        Rule defaultMatch = firstMatch(defaultRules, haystack, amount);
        if (defaultMatch != null) {
            return defaultMatch.category() == TransactionCategory.UNCATEGORIZED
                    ? NONE
                    : new Result(defaultMatch.category(), CategorySource.DEFAULT_RULE);
        }
        return NONE;
    }

    private static Rule firstMatch(List<Rule> rules, String haystack, BigDecimal amount) {
        for (Rule rule : rules) {
            if (rule.category() == TransactionCategory.INCOME && amount.signum() <= 0) {
                continue;
            }
            if (haystack.contains(" " + rule.keyword() + " ")) {
                return rule;
            }
        }
        return null;
    }

    private static List<Rule> sortedBySpecificity(Collection<Rule> rules) {
        List<Rule> sorted = new ArrayList<>(rules);
        sorted.sort(Comparator.comparingInt((Rule r) -> r.keyword().length()).reversed()
                .thenComparing(Rule::keyword));
        return sorted;
    }

    static List<Rule> loadDefaultRules() {
        List<Rule> rules = new ArrayList<>();
        try (InputStream in = Categorizer.class.getResourceAsStream("/categorization/default-rules.txt")) {
            if (in == null) {
                throw new IllegalStateException("default-rules.txt não encontrado no classpath");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq < 0) {
                    throw new IllegalStateException("linha inválida em default-rules.txt: " + line);
                }
                TransactionCategory category = TransactionCategory.valueOf(line.substring(0, eq).strip());
                for (String kw : line.substring(eq + 1).split(",")) {
                    String keyword = kw.strip();
                    if (!keyword.isEmpty()) {
                        rules.add(new Rule(keyword, category));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return rules;
    }
}
