package com.finpulse.explain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.explain.ExplainablePlan.Item;
import com.finpulse.explain.OutputGuardrail.Draft;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OutputGuardrailTest {

    private final OutputGuardrail guardrail = new OutputGuardrail(6, 1000, 2400);
    private final TemplateExplainer templates = new TemplateExplainer();

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    /** Plano com reserva completa: R$ 2.000 → Tesouro IPCA+ R$ 1.200, 3 BOVA11 a R$ 130, 1 HGLG11 a R$ 160. */
    static ExplainablePlan plan() {
        return new ExplainablePlan(d("2000.00"), d("10.00"), List.of(Rule.R2_TARGET_ALLOCATION),
                List.of(new Item("TESOURO-IPCA", "Tesouro IPCA+", AssetClass.FIXED_INCOME, d("1200.00"), null, null,
                                false),
                        new Item("BOVA11", "ETF Ibovespa", AssetClass.EQUITY, d("390.00"), d("3"), d("130.00"), false),
                        new Item("HGLG11", "FII logístico", AssetClass.REIT, d("160.00"), d("1"), d("160.00"), false)),
                d("250.00"), "TESOURO-SELIC", List.of(), d("9000.00"), d("9000.00"), d("0.00"), d("3000.00"), 3,
                d("0.60"), d("0.25"), d("0.15"), d("0.25"), 3, List.of(WarningCode.PARTIAL_HISTORY));
    }

    private Optional<FallbackReason> check(String why, String items, String risks) {
        ExplainablePlan p = plan();
        return guardrail.check(p, templates.explain(p), new Draft(List.of(why), List.of(items), List.of(risks)));
    }

    private static final String WHY = "Sua reserva já está completa, então o valor foi dividido para chegar perto do "
            + "alvo: 60% em renda fixa, 25% em ações e ETFs e 15% em fundos imobiliários.";
    private static final String ITEMS = "R$ 1.200,00 vão para o Tesouro IPCA+ (TESOURO-IPCA, exemplo). Também entram "
            + "3 cotas do BOVA11 (exemplo) a R$ 130,00 e 1 cota do HGLG11 (exemplo). Sobram R$ 250,00 no TESOURO-SELIC.";
    private static final String RISKS = "Renda variável oscila: pense em prazos de 5 anos ou mais. A média de gastos "
            + "ainda usa menos de 30 dias de histórico.";

    // ---------- aprova ----------

    @Test
    void approvesFaithfulRewrite() {
        assertThat(check(WHY, ITEMS, RISKS)).isEmpty();
    }

    @Test
    void approvesSimpleNumberEquivalences() {
        // R$ 1.200 = R$ 1.200,00 = R$ 1200; 25,0% = 25%; R$ 130 = R$ 130,00
        String items = "R$ 1200 no TESOURO-IPCA (exemplo), BOVA11 a R$ 130 cada e R$ 1.200 no total de renda fixa.";
        String why = "O teto por setor é de 25,0% e a renda fixa tem alvo de 60,00%.";
        assertThat(check(why, items, RISKS)).isEmpty();
    }

    @Test
    void approvesTheTemplateItselfForManyPlans() {
        // Sem falso positivo: o próprio texto-base (com "5 anos", "30 dias", "1 cota"...) sempre passa.
        ExplainablePlan p = plan();
        Explanation t = templates.explain(p);
        Draft asDraft = new Draft(t.blocks().get(0).paragraphs(), t.blocks().get(1).paragraphs(),
                t.blocks().get(2).paragraphs());
        assertThat(guardrail.check(p, t, asDraft)).isEmpty();
    }

    // ---------- números ----------

    @ParameterizedTest
    @ValueSource(strings = {
        "Você pode ter R$ 3.500,00 em 1 ano.",           // valor monetário inventado
        "Isso rende cerca de 12% ao ano.",                // percentual inventado
        "Em 7 anos o valor pode dobrar.",                 // prazo inventado
        "O CDI está em 14,9%.",                           // taxa fora do plano
        "Guarde R$ 3 por dia.",                           // 3 existe, mas não como dinheiro
        "Cerca de 3% da carteira.",                       // 3 existe, mas não como percentual
        "Aporte de R$ 2.000,01."                          // um centavo de diferença
    })
    void rejectsNumbersOutsideThePlan(String sentence) {
        assertThat(check(WHY + " " + sentence, ITEMS, RISKS)).contains(FallbackReason.GUARDRAIL_NUMBER);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "R$\u00a03 por dia.",                            // espaço não separável
        "R$\u202f3 por dia.",                            // espaço fino não separável
        "Cerca de 3\u00a0% ao mês.",
        "Algo como ８５ reais.",                          // dígitos de largura total
        "Você pode ter 3 mil reais a mais.",              // multiplicador sobre número autorizado
        "Pode chegar a 2 milhões.",
        "Use 1/3 do valor.",                              // fração
        "Até 15/3 você terá isso.",                       // data
        "É o 1º passo.",                                  // ordinal
        "Guarde 3 reais por dia."                         // "reais" = dinheiro: 3 não é valor do plano
    })
    void rejectsDisguisedNumbers(String sentence) {
        assertThat(check(WHY + " " + sentence, ITEMS, RISKS)).contains(FallbackReason.GUARDRAIL_NUMBER);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Ações podem subir 25% por ano.",                 // número do plano usado como projeção
        "Com a Selic de 15%, rende bem.",
        "Rende 60% ao ano.",
        "Rendimento de 25% em média.",
        "Cerca de 3 por cento ao mês.",
        "Rende 25 pontos percentuais.",
        "Rende sessenta por cento ao ano.",
        "Pode virar o dobro.",
        "Prefira o BOVA11."
    })
    void rejectsReturnClaimsEvenWithAuthorizedNumbers(String sentence) {
        assertThat(check(WHY + " " + sentence, ITEMS, RISKS)).contains(FallbackReason.GUARDRAIL_PHRASE);
    }

    @Test
    void numbersInsideTickersAreNotNumbers() {
        assertThat(OutputGuardrail.numbersIn("BOVA11 e HGLG11")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1.234,56|1234.56", "1.234|1234", "85,00|85", "85|85", "25,0|25", "4.5|4.5", "1.000.000|1000000", "0,50|0.5"
    })
    void parsesBrazilianNumbers(String raw, String expected) {
        assertThat(OutputGuardrail.parse(raw)).isEqualTo(new BigDecimal(expected));
    }

    // ---------- tickers ----------

    @ParameterizedTest
    @ValueSource(strings = {
        "Outra opção seria PETR4.",                // ticker B3 fora do plano
        "Ou o ITUB4F no fracionário.",             // com sufixo F
        "Algo como knri11 também serve.",          // em minúsculas
        "Ou o TESOURO-PREFIXADO.",                 // código com hífen fora do plano
        "Ou o tesouro-prefixado.",                 // em minúsculas
        "Ou o Tesouro Prefixado.",                 // pelo nome
        "Prefira AAPL ou IVV.",                    // ticker estrangeiro sem dígitos
        "Algo como o IVVB."
    })
    void rejectsTickersOutsideThePlan(String sentence) {
        assertThat(check(WHY, ITEMS + " " + sentence, RISKS)).contains(FallbackReason.GUARDRAIL_TICKER);
    }

    @Test
    void acronymsAreNotTickers() {
        assertThat(OutputGuardrail.tickersIn("CDI, IPCA+, FII, ETF, IR, B3, FGC, CDB e Selic no Tesouro Direto"))
                .isEmpty();
        assertThat(OutputGuardrail.tickersIn("Tesouro IPCA+ e Tesouro Selic")).containsExactlyInAnyOrder(
                "TESOURO-IPCA", "TESOURO-SELIC");
    }

    // ---------- frases ----------

    @ParameterizedTest
    @ValueSource(strings = {
        "O retorno é garantido.",
        "É um investimento sem risco.",
        "Com certeza vai render bem.",
        "Recomendo este fundo.",
        "Compre agora enquanto está barato.",
        "Não Tem Como Perder.",
        "Nao tem como perder.",
        "Rentabilidade GARANTIDA."
    })
    void rejectsForbiddenPhrases(String sentence) {
        assertThat(check(WHY, ITEMS, RISKS + " " + sentence)).contains(FallbackReason.GUARDRAIL_PHRASE);
    }

    @Test
    void phrasesRespectWordBoundaries() {
        // "comprei" e "garantidor" não são as palavras proibidas "compre"/"garantido".
        assertThat(guardrail.containsForbiddenPhrase("Ele comprei? Fundo garantidor de créditos.")).isFalse();
    }

    @Test
    void templatesNeverTriggerForbiddenPhrasesOrNumberTraps() {
        var t = ExplanationTemplates.loadDefault();
        for (String key : t.keys()) {
            assertThat(guardrail.containsForbiddenPhrase(t.text(key))).as(key).isFalse();
            assertThat(OutputGuardrail.hasNumberTrap(t.text(key))).as(key).isFalse();
        }
    }

    // ---------- estrutura e tamanho ----------

    @Test
    void rejectsEmptyBlocks() {
        assertThat(check(WHY, "   ", RISKS)).contains(FallbackReason.GUARDRAIL_EMPTY);
        ExplainablePlan p = plan();
        assertThat(guardrail.check(p, templates.explain(p), new Draft(List.of(WHY), List.of(), List.of(RISKS))))
                .contains(FallbackReason.GUARDRAIL_EMPTY);
    }

    @Test
    void rejectsTooLongBlocksOrTooManyParagraphs() {
        assertThat(check("a".repeat(1001), ITEMS, RISKS)).contains(FallbackReason.GUARDRAIL_LENGTH);
        ExplainablePlan p = plan();
        List<String> seven = List.of("a", "b", "c", "d", "e", "f", "g");
        assertThat(guardrail.check(p, templates.explain(p), new Draft(seven, List.of(ITEMS), List.of(RISKS))))
                .contains(FallbackReason.GUARDRAIL_LENGTH);
        String nine = "x".repeat(900);
        assertThat(check(nine, nine, nine)).contains(FallbackReason.GUARDRAIL_LENGTH); // total > 2400
    }
}
