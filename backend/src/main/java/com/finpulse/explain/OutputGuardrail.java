package com.finpulse.explain;

import com.finpulse.explain.ExplainablePlan.Item;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validador determinístico da reescrita do LLM (PRD §4.4). Java puro. Rejeita, e a explicação fica no template,
 * quando a resposta:
 * <ol>
 *   <li>tem bloco vazio ({@link FallbackReason#GUARDRAIL_EMPTY}) ou longo demais ({@link FallbackReason#GUARDRAIL_LENGTH});</li>
 *   <li>cita ticker/código de ativo fora do plano ({@link FallbackReason#GUARDRAIL_TICKER});</li>
 *   <li>cita número fora da lista autorizada ({@link FallbackReason#GUARDRAIL_NUMBER});</li>
 *   <li>usa frase proibida de garantia ou recomendação ({@link FallbackReason#GUARDRAIL_PHRASE}).</li>
 * </ol>
 *
 * <p><b>Números autorizados</b> = os do plano ∪ os do texto-base do template para o mesmo plano (assim "5 anos" e
 * "30 dias" passam). A comparação é por valor ({@code R$ 85} = {@code R$ 85,00}, {@code 25,0%} = {@code 25%},
 * {@code 1.234} = {@code 1234}) e por <b>tipo</b>: valor com {@code R$} só casa com valores monetários autorizados,
 * valor com {@code %} só com percentuais autorizados; número solto casa com qualquer número autorizado.
 *
 * <p>O aviso educacional não é verificado aqui porque não faz parte da explicação: é fixo na resposta da API.
 */
public final class OutputGuardrail {

    /** Número em formato pt-BR (milhar com ponto) ou simples; não pode estar colado a letras/dígitos antes. */
    private static final Pattern NUMBER = Pattern.compile(
            "(R\\$\\s?)?-?(?<![\\p{L}\\p{N}])(\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?|\\d+(?:[.,]\\d+)?)(?!\\d)"
                    + "(\\s?%|\\s+(?:reais|real)(?![\\p{L}]))?");
    private static final Pattern THOUSANDS = Pattern.compile("\\d{1,3}(?:\\.\\d{3})+");
    /** Ticker da B3 (BOVA11, PETR4, ITUB4F), em qualquer caixa. */
    private static final Pattern B3_TICKER = Pattern.compile("(?<![\\p{L}\\p{N}])([A-Za-z]{4}\\d{1,2}[Ff]?)(?![\\p{L}\\p{N}])");
    /** Código com hífen em maiúsculas (TESOURO-SELIC, CDB-DI-LIQ). */
    private static final Pattern CODE = Pattern.compile("(?<![\\p{L}\\p{N}-])([A-Z][A-Z0-9]*(?:-[A-Z0-9]+)+)(?![\\p{L}\\p{N}-])");
    /** Código de renda fixa em qualquer caixa ("tesouro-prefixado", "cdb-pre"). */
    private static final Pattern FIXED_CODE = Pattern.compile(
            "(?i)(?<![\\p{L}\\p{N}-])((?:tesouro|cdb|lci|lca|cri|cra)(?:-[a-z0-9]+)+)(?![\\p{L}\\p{N}-])");
    /** Título do Tesouro pelo nome ("Tesouro Prefixado", "tesouro ipca+") → código TESOURO-X. */
    private static final Pattern TREASURY_NAME = Pattern.compile("(?i)(?<![\\p{L}-])tesouro\\s+([a-z]+)");
    /** Qualquer sigla/código em maiúsculas de 3 a 6 letras, com ou sem dígitos (AAPL, IVV, PETR4). */
    private static final Pattern CAPS_TOKEN = Pattern.compile("(?<![\\p{L}\\p{N}-])([A-Z]{3,6}\\d{0,2})(?![\\p{L}\\p{N}-])");
    /** Siglas comuns que não são ativos. */
    private static final Set<String> ACRONYMS = Set.of("CDI", "IPCA", "FII", "FIIS", "ETF", "ETFS", "CDB", "CDBS",
            "LCI", "LCA", "FGC", "IOF", "SELIC", "BCB", "CVM", "PIX", "TED", "IPO", "PGBL", "VGBL");

    /** Formas que o template nunca usa e que mudam o sentido de um número autorizado. */
    private static final List<Pattern> NUMBER_TRAPS = List.of(
            Pattern.compile("(?i)\\d\\s*(mil|milh(ao|oes|ão|ões)|bilh(ao|oes|ão|ões)|bi|tri)(?![\\p{L}])"),
            Pattern.compile("(?<![\\p{L}])(mil|milh(ao|oes|ão|ões)|bilh(ao|oes|ão|ões))\\s+(de\\s+)?(reais|R\\$)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\d\\s*/\\s*\\d"),          // datas e frações (15/3, 1/3)
            Pattern.compile("\\d\\s*[ºª°]"));                // ordinais
    /** Rentabilidade por período ou atribuída a indicador: o template nunca projeta retorno. */
    private static final List<Pattern> RATE_CLAIMS = List.of(
            Pattern.compile("\\d\\s*%\\s*(ao|por|a|no|num)\\s+(ano|mes|semana|dia|periodo)"),
            Pattern.compile("(?<![\\p{L}])(a\\.a\\.|a\\.m\\.|a\\.d\\.)"),
            Pattern.compile("(selic|cdi|ipca|inflacao|juros|taxa)\\s+(de|em|a|esta em|ficou em)\\s+\\d"),
            Pattern.compile("(rende|rendera|renderia|rendem|renderao|rendimento de|retorno de|valoriza\\p{L}*|"
                    + "lucro de|ganho de|subir|sobe|cair|cai)\\s+(de\\s+|ate\\s+|cerca de\\s+|uns\\s+)?\\d"));

    public static final String DEFAULT_PHRASES = "explain/forbidden_phrases.txt";

    private final List<Pattern> forbidden;
    private final int maxParagraphsPerBlock;
    private final int maxBlockChars;
    private final int maxTotalChars;

    public OutputGuardrail(int maxParagraphsPerBlock, int maxBlockChars, int maxTotalChars) {
        this(loadPhrases(DEFAULT_PHRASES), maxParagraphsPerBlock, maxBlockChars, maxTotalChars);
    }

    OutputGuardrail(List<String> phrases, int maxParagraphsPerBlock, int maxBlockChars, int maxTotalChars) {
        this.forbidden = phrases.stream()
                .map(p -> Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(normalize(p)) + "(?![\\p{L}\\p{N}])"))
                .toList();
        this.maxParagraphsPerBlock = maxParagraphsPerBlock;
        this.maxBlockChars = maxBlockChars;
        this.maxTotalChars = maxTotalChars;
    }

    /** Resposta do LLM já lida do JSON: parágrafos de cada bloco, na ordem WHY, ITEMS, RISKS. */
    public record Draft(List<String> why, List<String> items, List<String> risks) {
        public Draft {
            why = List.copyOf(why);
            items = List.copyOf(items);
            risks = List.copyOf(risks);
        }

        List<List<String>> blocks() {
            return List.of(why, items, risks);
        }

        String fullText() {
            List<String> all = new ArrayList<>();
            blocks().forEach(all::addAll);
            return String.join("\n", all);
        }
    }

    /** Vazio = aprovado. Presente = motivo da rejeição (o primeiro encontrado, na ordem da documentação). */
    public Optional<FallbackReason> check(ExplainablePlan plan, Explanation template, Draft draft) {
        int total = 0;
        for (List<String> block : draft.blocks()) {
            if (block.isEmpty() || block.stream().anyMatch(p -> p == null || p.isBlank())) {
                return Optional.of(FallbackReason.GUARDRAIL_EMPTY);
            }
            int chars = block.stream().mapToInt(String::length).sum();
            if (block.size() > maxParagraphsPerBlock || chars > maxBlockChars) {
                return Optional.of(FallbackReason.GUARDRAIL_LENGTH);
            }
            total += chars;
        }
        if (total > maxTotalChars) {
            return Optional.of(FallbackReason.GUARDRAIL_LENGTH);
        }

        String raw = draft.fullText();
        // NFKC + espaços Unicode (U+00A0, U+202F...) viram espaço comum: "R$\u00a03" e "８５" são pegos.
        String text = unify(raw);
        if (!allowedTickers(plan).containsAll(tickersIn(text))) {
            return Optional.of(FallbackReason.GUARDRAIL_TICKER);
        }
        if (NUMBER_TRAPS.stream().anyMatch(p -> p.matcher(raw).find() || p.matcher(text).find())
                || !numbersAllowed(text, Allowed.of(plan, unify(templateText(template))))) {
            return Optional.of(FallbackReason.GUARDRAIL_NUMBER);
        }
        String normalized = normalize(text);
        if (forbidden.stream().anyMatch(p -> p.matcher(normalized).find())
                || RATE_CLAIMS.stream().anyMatch(p -> p.matcher(normalized).find())) {
            return Optional.of(FallbackReason.GUARDRAIL_PHRASE);
        }
        return Optional.empty();
    }

    /** Frase proibida no texto (usado também para garantir que os próprios templates não disparam o guardrail). */
    public boolean containsForbiddenPhrase(String text) {
        String normalized = normalize(unify(text));
        return forbidden.stream().anyMatch(p -> p.matcher(normalized).find())
                || RATE_CLAIMS.stream().anyMatch(p -> p.matcher(normalized).find());
    }

    /** Alguma forma numérica que o template nunca usa (multiplicador, fração/data, ordinal). */
    static boolean hasNumberTrap(String text) {
        String u = unify(text);
        return NUMBER_TRAPS.stream().anyMatch(p -> p.matcher(text).find() || p.matcher(u).find());
    }

    static String unify(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKC).replaceAll("[\\p{Zs}\\t]", " ");
    }

    // ---------- tickers ----------

    static Set<String> tickersIn(String text) {
        Set<String> out = new HashSet<>();
        Matcher m = B3_TICKER.matcher(text);
        while (m.find()) {
            out.add(m.group(1).toUpperCase(Locale.ROOT));
        }
        m = CODE.matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        m = FIXED_CODE.matcher(text);
        while (m.find()) {
            out.add(m.group(1).toUpperCase(Locale.ROOT));
        }
        m = TREASURY_NAME.matcher(normalize(text));
        while (m.find()) {
            if (!Set.of("direto", "nacional").contains(m.group(1))) {
                out.add("TESOURO-" + m.group(1).toUpperCase(Locale.ROOT));
            }
        }
        m = CAPS_TOKEN.matcher(text);
        while (m.find()) {
            if (!ACRONYMS.contains(m.group(1))) {
                out.add(m.group(1));
            }
        }
        return out;
    }

    private static Set<String> allowedTickers(ExplainablePlan p) {
        Set<String> out = new HashSet<>();
        p.items().forEach(i -> out.add(i.ticker().toUpperCase(Locale.ROOT)));
        p.accumulatingFor().forEach(t -> out.add(t.toUpperCase(Locale.ROOT)));
        if (p.leftoverTicker() != null) {
            out.add(p.leftoverTicker().toUpperCase(Locale.ROOT));
        }
        return out;
    }

    // ---------- números ----------

    enum Kind { MONEY, PERCENT, PLAIN }

    record Num(Kind kind, BigDecimal value) {
    }

    /** Números citados no texto, já normalizados (sem zeros à direita), com o tipo pelo contexto. */
    static List<Num> numbersIn(String text) {
        List<Num> out = new ArrayList<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            String suffix = m.group(3) == null ? null : m.group(3).strip();
            Kind kind = m.group(1) != null || (suffix != null && !suffix.equals("%")) ? Kind.MONEY
                    : suffix != null ? Kind.PERCENT : Kind.PLAIN;
            out.add(new Num(kind, parse(m.group(2))));
        }
        return out;
    }

    /** "1.234,56" → 1234.56; "1.234" → 1234; "85,00" → 85; "4.5" → 4.5 (ponto decimal só se não for milhar). */
    static BigDecimal parse(String raw) {
        String s;
        if (raw.contains(",")) {
            s = raw.replace(".", "").replace(',', '.');
        } else if (THOUSANDS.matcher(raw).matches()) {
            s = raw.replace(".", "");
        } else {
            s = raw;
        }
        return canonical(new BigDecimal(s));
    }

    private static BigDecimal canonical(BigDecimal v) {
        BigDecimal s = v.abs().stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0) : s;
    }

    private record Allowed(Set<BigDecimal> money, Set<BigDecimal> percent, Set<BigDecimal> any) {

        static Allowed of(ExplainablePlan p, String templateText) {
            Allowed a = new Allowed(new HashSet<>(), new HashSet<>(), new HashSet<>());
            for (Num n : numbersIn(templateText)) {
                a.add(n.kind(), n.value());
            }
            for (BigDecimal v : moneyOf(p)) {
                a.add(Kind.MONEY, canonical(v));
            }
            for (BigDecimal f : List.of(p.targetFixedIncome(), p.targetEquity(), p.targetReits(), p.sectorCap())) {
                if (f != null) {
                    a.add(Kind.PERCENT, canonical(f.movePointRight(2)));
                    a.add(Kind.PERCENT, canonical(f.movePointRight(2).setScale(1, RoundingMode.HALF_EVEN)));
                }
            }
            a.add(Kind.PLAIN, BigDecimal.valueOf(p.reserveMonths()));
            a.add(Kind.PLAIN, BigDecimal.valueOf(p.maxAssetsPerContribution()));
            for (Item i : p.items()) {
                if (i.quantity() != null) {
                    a.add(Kind.PLAIN, canonical(i.quantity()));
                }
            }
            return a;
        }

        private static List<BigDecimal> moneyOf(ExplainablePlan p) {
            List<BigDecimal> out = new ArrayList<>();
            for (BigDecimal v : new BigDecimal[] {p.amount(), p.minContribution(), p.leftover(), p.reserveTarget(),
                    p.reserveBalance(), p.reserveGapAfter(), p.essentialMonthly()}) {
                if (v != null) {
                    out.add(v);
                }
            }
            for (Item i : p.items()) {
                out.add(i.amount());
                if (i.unitPrice() != null) {
                    out.add(i.unitPrice());
                }
            }
            return out;
        }

        void add(Kind kind, BigDecimal v) {
            switch (kind) {
                case MONEY -> money.add(v);
                case PERCENT -> percent.add(v);
                case PLAIN -> { }
            }
            any.add(v);
        }
    }

    private static boolean numbersAllowed(String text, Allowed allowed) {
        for (Num n : numbersIn(text)) {
            Set<BigDecimal> pool = switch (n.kind()) {
                case MONEY -> allowed.money();
                case PERCENT -> allowed.percent();
                case PLAIN -> allowed.any();
            };
            if (!pool.contains(n.value())) {
                return false;
            }
        }
        return true;
    }

    private static String templateText(Explanation template) {
        StringBuilder sb = new StringBuilder();
        template.blocks().forEach(b -> b.paragraphs().forEach(p -> sb.append(p).append('\n')));
        return sb.toString();
    }

    // ---------- frases ----------

    static String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }

    static List<String> loadPhrases(String resource) {
        try (InputStream in = OutputGuardrail.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Lista de frases não encontrada: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                    .filter(l -> !l.isEmpty() && !l.startsWith("#")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
