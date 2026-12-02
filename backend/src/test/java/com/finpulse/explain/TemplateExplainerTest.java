package com.finpulse.explain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.explain.Explanation.BlockKind;
import com.finpulse.explain.ExplainablePlan.Item;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateExplainerTest {

    private final TemplateExplainer explainer = new TemplateExplainer();

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    private static Item reserve(String amount) {
        return new Item("TESOURO-SELIC", "Tesouro Selic", AssetClass.RESERVE_LIQUID, d(amount), null, null, false);
    }

    private static Item fixed(String amount) {
        return new Item("TESOURO-IPCA", "Tesouro IPCA+", AssetClass.FIXED_INCOME, d(amount), null, null, false);
    }

    private static Item equity(String qty, String price, String amount, boolean stale) {
        return new Item("BOVA11", "ETF Ibovespa", AssetClass.EQUITY, d(amount), d(qty), d(price), stale);
    }

    private static Item reit(String qty, String price, String amount) {
        return new Item("HGLG11", "FII de galpões logísticos", AssetClass.REIT, d(amount), d(qty), d(price), false);
    }

    private static ExplainablePlan plan(String amount, List<Rule> rules, List<Item> items, String leftover,
            List<String> accumulating, String reserveBalance, String gapAfter, List<WarningCode> warnings) {
        return new ExplainablePlan(d(amount), d("10.00"), rules, items, d(leftover), "TESOURO-SELIC", accumulating,
                d("9000.00"), d(reserveBalance), d(gapAfter), d("3000.00"), 3, d("0.60"), d("0.25"), d("0.15"),
                d("0.25"), 3, warnings);
    }

    // ---------- snapshots por combinação de regras ----------

    @Test
    void r0BelowMinimum() {
        var p = plan("7.50", List.of(Rule.R0_BELOW_MINIMUM), List.of(), "7.50", List.of(), "500.00", "8500.00",
                List.of());
        Snapshots.assertMatches("r0_below_minimum", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r0WithWarnings() {
        var p = plan("0.00", List.of(Rule.R0_BELOW_MINIMUM), List.of(), "0.00", List.of(), "500.00", "8500.00",
                List.of(WarningCode.COMMITMENTS_EXCEED_BALANCE, WarningCode.OVERDUE_INVOICE));
        Snapshots.assertMatches("r0_with_warnings", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r1BuildingReserve() {
        var p = plan("350.00", List.of(Rule.R1_RESERVE_FIRST), List.of(reserve("350.00")), "0.00", List.of(),
                "2000.00", "6650.00", List.of());
        Snapshots.assertMatches("r1_building_reserve", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r1CompletesExactly() {
        var p = plan("400.00", List.of(Rule.R1_RESERVE_FIRST), List.of(reserve("400.00")), "0.00", List.of(),
                "8600.00", "0.00", List.of());
        Snapshots.assertMatches("r1_completes_exactly", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r1CompletesAndExcessGoesToR2() {
        var p = plan("1500.00", List.of(Rule.R1_RESERVE_FIRST, Rule.R2_TARGET_ALLOCATION),
                List.of(reserve("400.00"), fixed("660.00"), equity("2", "130.00", "260.00", false)), "180.00",
                List.of(), "8600.00", "0.00", List.of());
        Snapshots.assertMatches("r1_completes_then_r2", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r2TargetAllocationFull() {
        var p = plan("2000.00", List.of(Rule.R2_TARGET_ALLOCATION),
                List.of(fixed("1200.00"), equity("3", "130.00", "390.00", false), reit("1", "160.00", "160.00")),
                "250.00", List.of(), "9000.00", "0.00", List.of());
        Snapshots.assertMatches("r2_target_allocation", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r2WithSectorCapAccumulatingAndWarnings() {
        var p = plan("300.00",
                List.of(Rule.R2_TARGET_ALLOCATION, Rule.R3_SECTOR_CAP, Rule.R4_ACCUMULATING),
                List.of(fixed("180.00"), equity("1", "62.10", "62.10", true)), "57.90", List.of("HGLG11"),
                "9000.00", "0.00", List.of(WarningCode.STALE_BALANCE, WarningCode.OPEN_INVOICE));
        Snapshots.assertMatches("r2_r3_r4_with_warnings", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r4WithoutQuotedAssetSaysNoQuote() {
        var p = plan("100.00", List.of(Rule.R2_TARGET_ALLOCATION, Rule.R4_ACCUMULATING), List.of(fixed("60.00")),
                "40.00", List.of(), "9000.00", "0.00", List.of());
        Snapshots.assertMatches("r4_no_quote", Snapshots.render(explainer.explain(p)));
    }

    // ---------- estrutura e cobertura ----------

    @Test
    void alwaysThreeBlocksInFixedOrderAndSourceTemplate() {
        var e = explainer.explain(plan("7.50", List.of(Rule.R0_BELOW_MINIMUM), List.of(), "7.50", List.of(),
                "0.00", "9000.00", List.of()));
        assertThat(e.blocks()).extracting(Explanation.Block::kind)
                .containsExactly(BlockKind.WHY, BlockKind.ITEMS, BlockKind.RISKS);
        assertThat(e.blocks()).allSatisfy(b -> assertThat(b.paragraphs()).isNotEmpty());
        assertThat(e.source()).isEqualTo(Explanation.Source.TEMPLATE);
    }

    @Test
    void everyRuleAndWarningHasATemplate() {
        var t = ExplanationTemplates.loadDefault();
        for (Rule r : Rule.values()) {
            assertThat(t.keys()).as("template para " + r).anyMatch(k -> k.startsWith("why." + r.name()));
        }
        for (WarningCode w : WarningCode.values()) {
            assertThat(t.has("risk.warning." + w.name())).as("template para " + w).isTrue();
        }
        for (AssetClass c : AssetClass.values()) {
            assertThat(t.has("item." + c.name())).as("template para " + c).isTrue();
        }
    }

    @Test
    void templatesNeverPromiseReturnsOrRecommend() {
        var t = ExplanationTemplates.loadDefault();
        List<String> forbidden = List.of("garantid", "sem risco", "certeza de", "vai render", "recomendo",
                "nao tem como perder", "lucro certo");
        for (String key : t.keys()) {
            String text = stripAccents(t.text(key));
            for (String f : forbidden) {
                assertThat(text).as(key).doesNotContain(f);
            }
        }
    }

    @Test
    void allTickersAreLabeledAsExamples() {
        var p = plan("2000.00", List.of(Rule.R2_TARGET_ALLOCATION, Rule.R4_ACCUMULATING),
                List.of(fixed("1200.00"), equity("3", "130.00", "390.00", false)), "410.00", List.of("HGLG11"),
                "9000.00", "0.00", List.of());
        String text = Snapshots.render(explainer.explain(p));
        for (String ticker : List.of("TESOURO-IPCA", "BOVA11", "HGLG11", "TESOURO-SELIC")) {
            int from = 0;
            int found = 0;
            for (int i = text.indexOf(ticker, from); i >= 0; i = text.indexOf(ticker, from)) {
                String after = text.substring(i + ticker.length());
                assertThat(after).as("ticker %s sem 'exemplo'", ticker).matches("(?s)(, exemplo| \\(exemplo\\)).*");
                from = i + ticker.length();
                found++;
            }
            assertThat(found).as(ticker).isPositive();
        }
    }

    @Test
    void renderFailsOnMissingKeyOrPlaceholder() {
        var t = ExplanationTemplates.loadDefault();
        assertThatThrownBy(() -> t.text("nao.existe")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> t.render("why.R5_MAX_ASSETS", Map.of()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("maxAssets");
    }

    @Test
    void r5WithMaxAssetsReached() {
        var p = plan("1500.00", List.of(Rule.R1_RESERVE_FIRST, Rule.R2_TARGET_ALLOCATION, Rule.R5_MAX_ASSETS),
                List.of(reserve("400.00"), fixed("660.00"), equity("2", "130.00", "260.00", false)), "180.00",
                List.of(), "8600.00", "0.00", List.of());
        Snapshots.assertMatches("r1_r2_r5_max_assets", Snapshots.render(explainer.explain(p)));
    }

    @Test
    void r0WithZeroBalanceDoesNotSayLeaveTheMoney() {
        var p = new ExplainablePlan(d("0.00"), d("0.00"), List.of(Rule.R0_BELOW_MINIMUM), List.of(), d("0.00"),
                "TESOURO-SELIC", List.of(), d("9000.00"), d("0.00"), d("9000.00"), d("3000.00"), 3, d("0.60"),
                d("0.25"), d("0.15"), d("0.25"), 3, List.of(WarningCode.COMMITMENTS_EXCEED_BALANCE));
        String why = explainer.explain(p).blocks().getFirst().paragraphs().getFirst();
        assertThat(why).contains("não sobra Saldo Livre").doesNotContain("R$ 0,00").doesNotContain("deixe esse dinheiro");
    }

    @Test
    void variableIncomeItemWithoutQuantityFailsInsteadOfLying() {
        var bad = new Item("BOVA11", "ETF Ibovespa", AssetClass.EQUITY, d("100.00"), null, null, false);
        var p = plan("100.00", List.of(Rule.R2_TARGET_ALLOCATION), List.of(bad), "0.00", List.of(), "9000.00",
                "0.00", List.of());
        assertThatThrownBy(() -> explainer.explain(p)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void duplicatedWarningCodesAppearOnce() {
        var p = plan("7.50", List.of(Rule.R0_BELOW_MINIMUM), List.of(), "7.50", List.of(), "0.00", "9000.00",
                List.of(WarningCode.OVERDUE_BILL, WarningCode.OVERDUE_BILL));
        var risks = explainer.explain(p).blocks().get(2).paragraphs();
        assertThat(risks).filteredOn(s -> s.contains("conta fixa vencida")).hasSize(1);
    }

    private static String stripAccents(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
