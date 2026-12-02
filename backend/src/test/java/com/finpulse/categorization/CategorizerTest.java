package com.finpulse.categorization;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.shared.text.TextNormalizer;
import com.finpulse.transaction.CategorySource;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CategorizerTest {

    private static final BigDecimal EXPENSE = new BigDecimal("-10.00");
    private static final BigDecimal INCOME = new BigDecimal("10.00");
    private final Categorizer categorizer = Categorizer.withDefaultRules();

    private Categorizer.Result categorize(String description, BigDecimal amount, List<Categorizer.Rule> userRules) {
        return categorizer.categorize(TextNormalizer.normalize(description), amount, userRules);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', value = {
            "PIX*PADARIA SAO JOAO           | GROCERIES",
            "COMPRA CARTAO Pão de Açúcar 12 | GROCERIES",
            "IFOOD *RESTAURANTE             | MEALS",
            "UBER *TRIP HELP.UBER.COM       | TRANSPORT",
            "UBER EATS PEDIDO               | MEALS",
            "DROGASIL 1234                  | HEALTH",
            "DEB AUT ENEL DISTRIBUICAO      | BILLS",
            "MERCADOLIVRE*VENDEDOR          | SHOPPING",
            "PAGAMENTO FATURA CARTAO        | CREDIT_CARD_PAYMENT",
            "APLICACAO CDB                  | INVESTMENT"
    })
    void appliesDefaultRules(String description, TransactionCategory expected) {
        var r = categorize(description, EXPENSE, List.of());
        assertThat(r.category()).isEqualTo(expected);
        assertThat(r.source()).isEqualTo(CategorySource.DEFAULT_RULE);
    }

    @Test
    void longestKeywordWins() {
        // "MERCADO PAGO" (intermediador → sem categoria) é mais longo que "MERCADO" (GROCERIES).
        var r = categorize("MERCADO PAGO *LOJA", EXPENSE, List.of());
        assertThat(r.category()).isEqualTo(TransactionCategory.UNCATEGORIZED);
        assertThat(r.source()).isEqualTo(CategorySource.NONE);
    }

    @Test
    void matchesWholeWordsOnly() {
        // "TIM" não pode casar dentro de "TIMBAUBA"; "UBER" não casa em "UBERLANDIA".
        assertThat(categorize("LOJA TIMBAUBA UBERLANDIA", EXPENSE, List.of()).source())
                .isEqualTo(CategorySource.NONE);
    }

    @Test
    void incomeRulesOnlyMatchPositiveAmounts() {
        assertThat(categorize("PAGTO SALARIO", INCOME, List.of()).category()).isEqualTo(TransactionCategory.INCOME);
        assertThat(categorize("PAGTO SALARIO", EXPENSE, List.of()).category())
                .isEqualTo(TransactionCategory.UNCATEGORIZED);
    }

    @Test
    void userRulesTakePrecedenceOverDefaultEvenIfShorter() {
        var userRules = List.of(new Categorizer.Rule("PADARIA", TransactionCategory.MEALS));
        var r = categorize("PIX PADARIA SAO JOAO", EXPENSE, userRules);
        assertThat(r.category()).isEqualTo(TransactionCategory.MEALS);
        assertThat(r.source()).isEqualTo(CategorySource.USER_RULE);
    }

    @Test
    void mostSpecificUserRuleWins() {
        var userRules = List.of(
                new Categorizer.Rule("JOAO", TransactionCategory.TRANSFER),
                new Categorizer.Rule("JOAO SILVA ALUGUEL", TransactionCategory.BILLS));
        assertThat(categorize("PIX ENVIADO JOAO SILVA ALUGUEL", EXPENSE, userRules).category())
                .isEqualTo(TransactionCategory.BILLS);
    }

    @Test
    void unknownDescriptionIsUncategorized() {
        var r = categorize("XPTO 123", EXPENSE, List.of());
        assertThat(r.category()).isEqualTo(TransactionCategory.UNCATEGORIZED);
        assertThat(r.source()).isEqualTo(CategorySource.NONE);
    }

    @Test
    void defaultRulesFileIsWellFormed() {
        assertThat(Categorizer.loadDefaultRules())
                .isNotEmpty()
                .allSatisfy(rule -> assertThat(rule.keyword()).isEqualTo(TextNormalizer.normalize(rule.keyword())));
    }
}
