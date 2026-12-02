package com.finpulse.explain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.engine.allocation.AllocationModel.AllocationInput;
import com.finpulse.engine.allocation.AllocationModel.CatalogAsset;
import com.finpulse.engine.allocation.AllocationModel.Holding;
import com.finpulse.engine.allocation.AllocationModel.RecommendationPlan;
import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.allocation.AllocationModel.TargetAllocation;
import com.finpulse.engine.allocation.RiskFirstAllocator;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Explicação sobre planos gerados pelo {@link RiskFirstAllocator} real (não montados à mão), para garantir que os
 * textos não afirmam nada falso nas combinações de regras que o motor de fato produz.
 */
class TemplateExplainerAllocatorTest {

    private static final CatalogAsset SELIC = new CatalogAsset("TESOURO-SELIC", "Tesouro Selic",
            AssetClass.RESERVE_LIQUID, "GOVERNMENT", 1, null);
    private static final CatalogAsset IPCA = new CatalogAsset("TESOURO-IPCA", "Tesouro IPCA+",
            AssetClass.FIXED_INCOME, "GOVERNMENT", 1, null);

    private final RiskFirstAllocator allocator = new RiskFirstAllocator();
    private final TemplateExplainer explainer = new TemplateExplainer();

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    private static CatalogAsset equity(String ticker, String sector, String price) {
        return new CatalogAsset(ticker, ticker, AssetClass.EQUITY, sector, 1, d(price));
    }

    private record Case(RecommendationPlan plan, String why, String all) {
    }

    private Case run(String amount, String reserveBalance, TargetAllocation target, List<Holding> holdings,
            List<CatalogAsset> extra, int maxAssets) {
        List<CatalogAsset> catalog = new ArrayList<>(List.of(SELIC, IPCA));
        catalog.addAll(extra);
        // Meta da reserva = 3.000 × 3 = 9.000.
        RecommendationPlan rp = allocator.allocate(new AllocationInput(d(amount), d("10.00"), d("3000.00"), 3,
                d(reserveBalance), target, holdings, catalog, d("0.25"), maxAssets));
        ExplainablePlan p = new ExplainablePlan(rp.amount(), d("10.00"), rp.rules(),
                rp.items().stream().map(i -> new ExplainablePlan.Item(i.ticker(), i.name(), i.assetClass(), i.amount(),
                        i.quantity(), i.unitPrice(), false)).toList(),
                rp.leftover(), rp.leftoverTicker(), rp.accumulatingFor(), rp.reserveTarget(), rp.reserveBalance(),
                rp.reserveGapAfter(), d("3000.00"), 3, target.fixedIncome(), target.equity(), target.reits(),
                d("0.25"), maxAssets, List.of());
        Explanation e = explainer.explain(p);
        // Sem falso positivo: o texto-base de qualquer plano real passa no guardrail (limites de tamanho à parte).
        var asDraft = new OutputGuardrail.Draft(e.blocks().get(0).paragraphs(), e.blocks().get(1).paragraphs(),
                e.blocks().get(2).paragraphs());
        assertThat(new OutputGuardrail(100, 100_000, 100_000).check(p, e, asDraft)).as("template no guardrail").isEmpty();
        String why = String.join(" ", e.blocks().get(0).paragraphs());
        String all = Snapshots.render(e);
        return new Case(rp, why, all);
    }

    private static TargetAllocation defaultTarget() {
        return new TargetAllocation(d("0.60"), d("0.25"), d("0.15"));
    }

    private static TargetAllocation onlyEquity() {
        return new TargetAllocation(d("0"), d("1"), d("0"));
    }

    @Test
    void reserveCompletedExactly() {
        Case c = run("400.00", "8600.00", defaultTarget(), List.of(), List.of(), 3);
        assertThat(c.plan().rules()).containsExactly(Rule.R1_RESERVE_FIRST);
        assertThat(c.why()).contains("completa a sua reserva").doesNotContain("pequeno valor que passou");
        assertThat(c.all()).doesNotContain("Enquanto a reserva não estiver completa");
    }

    @Test
    void reserveCompletedWithRestBelowMinimum() {
        Case c = run("405.00", "8600.00", defaultTarget(), List.of(), List.of(), 3);
        assertThat(c.plan().rules()).containsExactly(Rule.R1_RESERVE_FIRST);
        assertThat(c.plan().items().getFirst().amount()).isEqualByComparingTo("405.00");
        assertThat(c.why()).contains("completa a sua reserva").contains("pequeno valor que passou da meta");
    }

    @Test
    void reserveStillBuilding() {
        Case c = run("350.00", "2000.00", defaultTarget(), List.of(), List.of(), 3);
        assertThat(c.why()).contains("ainda não está completa").contains("faltarão R$ 6.650,00");
        assertThat(c.all()).contains("Enquanto a reserva não estiver completa");
    }

    @Test
    void reserveCompletedThenTargetAllocation() {
        Case c = run("1500.00", "8600.00", defaultTarget(), List.of(),
                List.of(equity("BOVA11", "BROAD", "100.00")), 3);
        assertThat(c.plan().rules()).contains(Rule.R1_RESERVE_FIRST, Rule.R2_TARGET_ALLOCATION);
        assertThat(c.why()).contains("completa a sua reserva").contains("O que passou da meta da reserva")
                .doesNotContain("pequeno valor");
    }

    @Test
    void sectorCapWithAccumulatingDoesNotBlameThePrice() {
        // BOVA11 é o único com cotação e seu setor já é 80% da renda variável: pulado pelo teto, R$ 500 comprariam 5.
        List<Holding> h = List.of(new Holding("BOVA11", AssetClass.EQUITY, "BROAD", d("4000.00")),
                new Holding("ITUB4", AssetClass.EQUITY, "FINANCIAL", d("1000.00")));
        Case c = run("500.00", "9000.00", onlyEquity(), h, List.of(equity("BOVA11", "BROAD", "100.00")), 3);
        assertThat(c.plan().rules()).contains(Rule.R3_SECTOR_CAP, Rule.R4_ACCUMULATING);
        assertThat(c.plan().accumulatingFor()).containsExactly("BOVA11");
        assertThat(c.why()).doesNotContain("não era suficiente").contains("não virou compra hoje")
                .contains("evitou ou reduziu");
    }

    @Test
    void sectorCapByReducingQuantityDoesNotSaySectorsWereLeftOut() {
        // 4 setores, A com 22,5%: compraria 50 cotas de R$ 10, o teto reduz para 13.
        List<Holding> h = List.of(new Holding("AAAA3", AssetClass.EQUITY, "A", d("900.00")),
                new Holding("BBBB3", AssetClass.EQUITY, "B", d("1000.00")),
                new Holding("CCCC3", AssetClass.EQUITY, "C", d("1000.00")),
                new Holding("DDDD3", AssetClass.EQUITY, "D", d("1100.00")));
        Case c = run("500.00", "9000.00", onlyEquity(), h, List.of(equity("AAAA3", "A", "10.00")), 3);
        assertThat(c.plan().rules()).contains(Rule.R3_SECTOR_CAP).doesNotContain(Rule.R4_ACCUMULATING);
        assertThat(c.plan().items()).anySatisfy(i -> assertThat(i.quantity()).isEqualByComparingTo("13"));
        assertThat(c.why()).contains("evitou ou reduziu").contains("Na sua renda variável")
                .doesNotContain("ficaram de fora");
    }

    @Test
    void accumulatingBecauseOfPriceSaysItDidNotFit() {
        Case c = run("100.00", "9000.00", new TargetAllocation(d("0"), d("0"), d("1")), List.of(),
                List.of(new CatalogAsset("HGLG11", "FII logístico", AssetClass.REIT, "LOGISTICS", 1, d("160.00"))), 3);
        assertThat(c.plan().rules()).contains(Rule.R4_ACCUMULATING).doesNotContain(Rule.R3_SECTOR_CAP);
        assertThat(c.why()).contains("HGLG11 (exemplo) não era suficiente para comprar nem uma cota");
    }

    @Test
    void classWithoutAnyQuoteSaysNoQuote() {
        Case c = run("500.00", "9000.00", onlyEquity(), List.of(), List.of(), 3);
        assertThat(c.plan().rules()).contains(Rule.R4_ACCUMULATING);
        assertThat(c.plan().accumulatingFor()).isEmpty();
        assertThat(c.why()).contains("não havia cotação disponível").doesNotContain("nem uma cota");
    }

    @Test
    void maxAssetsReached() {
        Case c = run("1500.00", "8600.00", defaultTarget(), List.of(),
                List.of(equity("BOVA11", "BROAD", "10.00")), 2);
        assertThat(c.plan().rules()).contains(Rule.R5_MAX_ASSETS);
        assertThat(c.plan().items()).hasSize(2);
        assertThat(c.why()).contains("no máximo 2 ativos");
    }

    @Test
    void belowMinimum() {
        Case c = run("7.50", "0.00", defaultTarget(), List.of(), List.of(), 3);
        assertThat(c.plan().rules()).containsExactly(Rule.R0_BELOW_MINIMUM);
        assertThat(c.why()).contains("R$ 7,50").contains("abaixo do mínimo de R$ 10,00");
    }
}
