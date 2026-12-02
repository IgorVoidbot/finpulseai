package com.finpulse.engine.allocation;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.engine.allocation.AllocationModel.AllocationInput;
import com.finpulse.engine.allocation.AllocationModel.CatalogAsset;
import com.finpulse.engine.allocation.AllocationModel.Holding;
import com.finpulse.engine.allocation.AllocationModel.PlanItem;
import com.finpulse.engine.allocation.AllocationModel.RecommendationPlan;
import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.allocation.AllocationModel.TargetAllocation;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/*
 * Bordas: R0 (abaixo do mínimo e zero); R1 total (reserva absorve tudo, nenhuma renda variável); R1 parcial com
 * excedente; excedente < mínimo vai para a reserva; rateio por déficit (rebalanceamento só com aportes);
 * ativo mais caro que o bucket (R4, acumulando); escolha por prioridade e nunca por preço; R3 pulando setor no
 * teto; R3 limitando quantidade quando o teto é atingível; R5 com reserva + 3 classes; resíduo de centavos.
 * Propriedade (3.000 cenários aleatórios): conservação exata, escala 2, trava de reserva, teto setorial,
 * quantidades inteiras, custo = quantidade × preço, tickers do catálogo, ≤ N ativos.
 */
class RiskFirstAllocatorTest {

    private static final BigDecimal CAP = new BigDecimal("0.25");
    private static final TargetAllocation DEFAULT_TARGET = new TargetAllocation(new BigDecimal("0.60"),
            new BigDecimal("0.25"), new BigDecimal("0.15"));
    private final RiskFirstAllocator allocator = new RiskFirstAllocator();

    private static CatalogAsset rf(String t, AssetClass c, int prio) {
        return new CatalogAsset(t, t, c, "GOVERNMENT", prio, null);
    }

    private static CatalogAsset rv(String t, AssetClass c, String sector, int prio, String price) {
        return new CatalogAsset(t, t, c, sector, prio, new BigDecimal(price));
    }

    /** Catálogo realista: ETF barato não é escolhido só por ser barato — prioridade manda. */
    private static List<CatalogAsset> catalog() {
        return List.of(
                rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10), rf("CDB-DI-LIQ", AssetClass.RESERVE_LIQUID, 20),
                rf("TESOURO-IPCA", AssetClass.FIXED_INCOME, 10),
                rv("BOVA11", AssetClass.EQUITY, "BROAD_MARKET_BR", 10, "130.00"),
                rv("IVVB11", AssetClass.EQUITY, "INTERNATIONAL", 20, "380.00"),
                rv("ITUB4", AssetClass.EQUITY, "FINANCIAL", 50, "35.00"),
                rv("ABEV3", AssetClass.EQUITY, "CONSUMER", 100, "12.00"),
                rv("KNRI11", AssetClass.REIT, "HYBRID_RE", 10, "160.00"),
                rv("MXRF11", AssetClass.REIT, "RE_RECEIVABLES", 40, "9.80"));
    }

    private static AllocationInput input(String amount, String reserveBalance, List<Holding> holdings,
            List<CatalogAsset> catalog, TargetAllocation target) {
        return new AllocationInput(new BigDecimal(amount), new BigDecimal("10.00"), new BigDecimal("2000.00"), 3,
                new BigDecimal(reserveBalance), target, holdings, catalog, CAP, 3);
    }

    private static BigDecimal sum(RecommendationPlan p) {
        return p.items().stream().map(PlanItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add).add(p.leftover());
    }

    @Test
    void r0BelowMinimumKeepsEverythingInLiquidity() {
        RecommendationPlan p = allocator.allocate(input("9.99", "0", List.of(), catalog(), DEFAULT_TARGET));
        assertThat(p.rules()).containsExactly(Rule.R0_BELOW_MINIMUM);
        assertThat(p.items()).isEmpty();
        assertThat(p.leftover()).isEqualByComparingTo("9.99");
        assertThat(allocator.allocate(input("0", "0", List.of(), catalog(), DEFAULT_TARGET)).rules())
                .containsExactly(Rule.R0_BELOW_MINIMUM);
    }

    @Test
    void r1ReserveAbsorbsEverythingAndBlocksVariableIncome() {
        // Meta = 2.000 × 3 = 6.000; reserva 1.000 → falta 5.000; aporte de 300 vai todo para a reserva.
        RecommendationPlan p = allocator.allocate(input("300.00", "1000.00", List.of(), catalog(), DEFAULT_TARGET));
        assertThat(p.rules()).containsExactly(Rule.R1_RESERVE_FIRST);
        assertThat(p.items()).singleElement().satisfies(i -> {
            assertThat(i.ticker()).isEqualTo("TESOURO-SELIC");
            assertThat(i.amount()).isEqualByComparingTo("300.00");
        });
        assertThat(p.reserveTarget()).isEqualByComparingTo("6000.00");
        assertThat(p.reserveGapAfter()).isEqualByComparingTo("4700.00");
        assertThat(p.leftover()).isEqualByComparingTo("0.00");
    }

    @Test
    void r1CompletesReserveAndExcessFollowsToR2() {
        // Falta 100 para a meta; 300 − 100 = 200 seguem para o rateio (carteira vazia → 120 / 50 / 30).
        RecommendationPlan p = allocator.allocate(input("300.00", "5900.00", List.of(), catalog(), DEFAULT_TARGET));
        assertThat(p.rules()).startsWith(Rule.R1_RESERVE_FIRST, Rule.R2_TARGET_ALLOCATION).contains(Rule.R5_MAX_ASSETS);
        assertThat(p.items()).extracting(PlanItem::ticker).containsExactly("TESOURO-SELIC", "TESOURO-IPCA", "ITUB4");
        assertThat(p.items().get(0).amount()).isEqualByComparingTo("100.00");
        assertThat(p.items().get(1).amount()).isEqualByComparingTo("120.00");
        // Ações (50): BOVA11 (130) e IVVB11 (380) não cabem; ITUB4 (prioridade 50) cabe 1 × 35 → troco 15.
        assertThat(p.items().get(2).quantity()).isEqualByComparingTo("1");
        assertThat(p.items().get(2).amount()).isEqualByComparingTo("35.00");
        // FIIs (30) não entram: já são 3 ativos (R5). Sobra = 15 + 30 = 45.
        assertThat(p.leftover()).isEqualByComparingTo("45.00");
        assertThat(p.reserveGapAfter()).isEqualByComparingTo("0.00");
        assertThat(sum(p)).isEqualByComparingTo("300.00");
    }

    @Test
    void smallExcessAfterReserveStaysInReserve() {
        // Falta 295; excedente de 5 < mínimo (10) → vai junto para a reserva.
        RecommendationPlan p = allocator.allocate(input("300.00", "5705.00", List.of(), catalog(), DEFAULT_TARGET));
        assertThat(p.rules()).containsExactly(Rule.R1_RESERVE_FIRST);
        assertThat(p.items()).singleElement().satisfies(i -> assertThat(i.amount()).isEqualByComparingTo("300.00"));
    }

    @Test
    void reserveCompleteSplitsByTargetAcrossThreeClasses() {
        // Carteira vazia, 200 → RF 120 / Ações 50 / FIIs 30.
        RecommendationPlan p = allocator.allocate(input("200.00", "6000.00", List.of(), catalog(), DEFAULT_TARGET));
        assertThat(p.rules()).containsExactly(Rule.R2_TARGET_ALLOCATION);
        assertThat(p.items()).extracting(PlanItem::ticker).containsExactly("TESOURO-IPCA", "ITUB4", "MXRF11");
        assertThat(p.items().get(0).amount()).isEqualByComparingTo("120.00");
        // Ações 50: BOVA11 (130) e IVVB11 (380) não cabem → ITUB4 1 × 35,00 (troco 15,00).
        assertThat(p.items().get(1).amount()).isEqualByComparingTo("35.00");
        // FIIs 30: KNRI11 (160) não cabe → MXRF11 3 × 9,80 = 29,40 (troco 0,60).
        assertThat(p.items().get(2).quantity()).isEqualByComparingTo("3");
        assertThat(p.items().get(2).amount()).isEqualByComparingTo("29.40");
        assertThat(p.leftover()).isEqualByComparingTo("15.60");
        assertThat(sum(p)).isEqualByComparingTo("200.00");
    }

    @Test
    void accumulatesWhenNoUnitFitsTheBucket() {
        var expensive = List.of(rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10),
                rf("TESOURO-IPCA", AssetClass.FIXED_INCOME, 10),
                rv("BOVA11", AssetClass.EQUITY, "BROAD_MARKET_BR", 10, "130.00"),
                rv("KNRI11", AssetClass.REIT, "HYBRID_RE", 10, "160.00"));
        RecommendationPlan p = allocator.allocate(input("200.00", "6000.00", List.of(), expensive, DEFAULT_TARGET));
        assertThat(p.rules()).containsExactly(Rule.R2_TARGET_ALLOCATION, Rule.R4_ACCUMULATING);
        assertThat(p.items()).extracting(PlanItem::ticker).containsExactly("TESOURO-IPCA");
        assertThat(p.accumulatingFor()).containsExactly("BOVA11", "KNRI11");
        assertThat(p.leftover()).isEqualByComparingTo("80.00"); // 50 + 30
        assertThat(p.leftoverTicker()).isEqualTo("TESOURO-SELIC");
    }

    @Test
    void capOfOneHundredPercentMeansNoCap() {
        var holdings = List.of(new Holding("ITUB4", AssetClass.EQUITY, "FINANCIAL", new BigDecimal("900.00")));
        var cat = List.of(rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10),
                rv("ITUB4", AssetClass.EQUITY, "FINANCIAL", 50, "10.00"));
        var in = new AllocationInput(new BigDecimal("100.00"), new BigDecimal("10.00"), new BigDecimal("2000.00"), 3,
                new BigDecimal("6000.00"), new TargetAllocation(BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO),
                holdings, cat, BigDecimal.ONE, 3);
        assertThat(allocator.allocate(in).items()).singleElement()
                .satisfies(i -> assertThat(i.quantity()).isEqualByComparingTo("10"));
    }

    @Test
    void choosesByPriorityAmongAffordableNeverByCheapestPrice() {
        RecommendationPlan p = allocator.allocate(input("200.00", "6000.00", List.of(), catalog(), DEFAULT_TARGET));
        // Ações: ABEV3 (12,00) é mais barata que ITUB4 (35,00), mas ITUB4 tem prioridade melhor (50 < 100).
        assertThat(p.items()).extracting(PlanItem::ticker).contains("ITUB4").doesNotContain("ABEV3");
    }

    @Test
    void rebalancesOnlyWithContributionsProportionalToDeficits() {
        // Carteira: 1.000 em renda fixa. Aporte 100 → total 1.100. Alvos: RF 660 (excesso), Ações 275, FIIs 165.
        // Déficits: RF 0, Ações 275, FIIs 165 (soma 440) → Ações 100×275/440 = 62,50; FIIs 37,50; RF 0.
        var holdings = List.of(new Holding("TESOURO-IPCA", AssetClass.FIXED_INCOME, "GOVERNMENT",
                new BigDecimal("1000.00")));
        var cheap = List.of(rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10),
                rf("TESOURO-IPCA", AssetClass.FIXED_INCOME, 10),
                rv("ITUB4", AssetClass.EQUITY, "FINANCIAL", 50, "12.50"),
                rv("MXRF11", AssetClass.REIT, "RE_RECEIVABLES", 40, "7.50"));
        RecommendationPlan p = allocator.allocate(input("100.00", "6000.00", holdings, cheap, DEFAULT_TARGET));

        assertThat(p.items()).extracting(PlanItem::ticker).containsExactly("ITUB4", "MXRF11");
        assertThat(p.items().get(0).quantity()).isEqualByComparingTo("5");   // 62,50 / 12,50
        assertThat(p.items().get(1).quantity()).isEqualByComparingTo("5");   // 37,50 / 7,50
        assertThat(p.leftover()).isEqualByComparingTo("0.00");
    }

    @Test
    void sectorCapLimitsQuantityWhenAchievable() {
        // RV atual: FINANCIAL 300, INDUSTRIAL 300, UTILITIES 300, MATERIALS 100 (total 1.000).
        var holdings = List.of(
                new Holding("ITUB4", AssetClass.EQUITY, "FINANCIAL", new BigDecimal("300.00")),
                new Holding("WEGE3", AssetClass.EQUITY, "INDUSTRIAL", new BigDecimal("300.00")),
                new Holding("TAEE11", AssetClass.EQUITY, "UTILITIES", new BigDecimal("300.00")),
                new Holding("VALE3", AssetClass.EQUITY, "MATERIALS", new BigDecimal("100.00")));
        var cat = List.of(rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10),
                rv("ITUB4", AssetClass.EQUITY, "FINANCIAL", 50, "10.00"),
                rv("VALE3", AssetClass.EQUITY, "MATERIALS", 80, "10.00"),
                rv("PETR4", AssetClass.EQUITY, "ENERGY", 90, "10.00"));
        var allEquity = new TargetAllocation(BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO);

        // ENERGY (0%) vem primeiro. Teto: q ≤ (0,25×1.000 − 0) / (10 × 0,75) = 33,3 → 33 cotas.
        RecommendationPlan p = allocator.allocate(input("1000.00", "6000.00", holdings, cat, allEquity));
        assertThat(p.items()).singleElement().satisfies(i -> {
            assertThat(i.ticker()).isEqualTo("PETR4");
            assertThat(i.quantity()).isEqualByComparingTo("33");
            assertThat(i.amount()).isEqualByComparingTo("330.00");
        });
        assertThat(p.rules()).contains(Rule.R3_SECTOR_CAP);
        assertThat(p.leftover()).isEqualByComparingTo("670.00");
        // Após o aporte: 330 / 1.330 = 24,8% ≤ 25%.

        // Aporte menor (200) cabe inteiro sem tocar o teto: 20 cotas, 200/1.200 = 16,7%.
        RecommendationPlan small = allocator.allocate(input("200.00", "6000.00", holdings, cat, allEquity));
        assertThat(small.items().getFirst().quantity()).isEqualByComparingTo("20");
        assertThat(small.rules()).doesNotContain(Rule.R3_SECTOR_CAP);
    }

    @Test
    void sectorAlreadyAboveCapIsNeverBought() {
        var holdings = List.of(
                new Holding("ITUB4", AssetClass.EQUITY, "FINANCIAL", new BigDecimal("600.00")),
                new Holding("WEGE3", AssetClass.EQUITY, "INDUSTRIAL", new BigDecimal("400.00")));
        var cat = List.of(rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10),
                rv("ITUB4", AssetClass.EQUITY, "FINANCIAL", 50, "10.00"),
                rv("WEGE3", AssetClass.EQUITY, "INDUSTRIAL", 60, "10.00"));
        var allEquity = new TargetAllocation(BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO);
        RecommendationPlan p = allocator.allocate(input("100.00", "6000.00", holdings, cat, allEquity));
        assertThat(p.items()).isEmpty();
        assertThat(p.rules()).contains(Rule.R3_SECTOR_CAP, Rule.R4_ACCUMULATING);
        assertThat(p.leftover()).isEqualByComparingTo("100.00");
    }

    @Test
    void centResidueOfSplitGoesToLeftover() {
        var thirds = new TargetAllocation(new BigDecimal("0.33333333"), new BigDecimal("0.33333333"),
                new BigDecimal("0.33333334"));
        var onlyRf = List.of(rf("TESOURO-SELIC", AssetClass.RESERVE_LIQUID, 10),
                rf("TESOURO-IPCA", AssetClass.FIXED_INCOME, 10));
        // 100,01 dividido em terços truncados: 33,33 por classe → RF recebe 33,33; ações e FIIs não têm ativo
        // cotado → R4; sobra = 33,33 + 33,33 + 0,02 de resíduo.
        RecommendationPlan p = allocator.allocate(input("100.01", "6000.00", List.of(), onlyRf, thirds));
        assertThat(p.items()).singleElement().satisfies(i -> assertThat(i.amount()).isEqualByComparingTo("33.33"));
        assertThat(p.leftover()).isEqualByComparingTo("66.68");
        assertThat(sum(p)).isEqualByComparingTo("100.01");
    }

    // ---------------- propriedade ----------------

    @Test
    void invariantsHoldForRandomScenarios() {
        Random rnd = new Random(20261202L);
        String[] sectors = {"A", "B", "C", "D", "E", "F"};
        for (int run = 0; run < 3000; run++) {
            List<CatalogAsset> cat = new ArrayList<>();
            cat.add(rf("RES", AssetClass.RESERVE_LIQUID, 10));
            if (rnd.nextBoolean()) {
                cat.add(rf("FI", AssetClass.FIXED_INCOME, 10));
            }
            int nRv = 1 + rnd.nextInt(8);
            for (int i = 0; i < nRv; i++) {
                AssetClass c = rnd.nextBoolean() ? AssetClass.EQUITY : AssetClass.REIT;
                String price = BigDecimal.valueOf(100 + rnd.nextInt(40000), 2).toPlainString(); // 1,00 a 400,99
                cat.add(rv("T" + i, c, sectors[rnd.nextInt(sectors.length)], rnd.nextInt(100), price));
            }
            List<Holding> holdings = new ArrayList<>();
            for (CatalogAsset a : cat) {
                if (a.assetClass() != AssetClass.RESERVE_LIQUID && rnd.nextInt(3) == 0) {
                    holdings.add(new Holding(a.ticker(), a.assetClass(), a.sector(),
                            BigDecimal.valueOf(rnd.nextInt(500000), 2)));
                }
            }
            int a1 = rnd.nextInt(1000), a2 = rnd.nextInt(1000 - a1 + 1);
            var target = new TargetAllocation(BigDecimal.valueOf(a1, 3), BigDecimal.valueOf(a2, 3),
                    BigDecimal.valueOf(1000 - a1 - a2, 3));
            BigDecimal amount = BigDecimal.valueOf(rnd.nextInt(300000), 2);
            BigDecimal essential = BigDecimal.valueOf(rnd.nextInt(500000), 2);
            BigDecimal reserve = BigDecimal.valueOf(rnd.nextInt(2000000), 2);
            BigDecimal cap = new BigDecimal(List.of("0.25", "0.30", "0.50", "1").get(rnd.nextInt(4)));
            int maxAssets = 1 + rnd.nextInt(4);
            var in = new AllocationInput(amount, new BigDecimal("10.00"), essential, 3 + rnd.nextInt(10), reserve,
                    target, holdings, cat, cap, maxAssets);

            RecommendationPlan p = allocator.allocate(in);
            String ctx = "run " + run;

            // 1. Conservação exata e escala monetária.
            assertThat(sum(p)).as(ctx).isEqualByComparingTo(p.amount());
            assertThat(p.amount()).as(ctx).isEqualByComparingTo(amount.setScale(2));
            assertThat(p.leftover().signum()).as(ctx).isGreaterThanOrEqualTo(0);
            p.items().forEach(i -> {
                assertThat(i.amount().scale()).as(ctx).isEqualTo(2);
                assertThat(i.amount().signum()).as(ctx).isPositive();
            });
            assertThat(p.leftover().scale()).as(ctx).isEqualTo(2);

            // 2. Trava de reserva: se reserva + aporte ≤ meta, nada além da reserva.
            BigDecimal target3 = essential.multiply(BigDecimal.valueOf(in.reserveMonths())).setScale(2, RoundingMode.HALF_EVEN);
            if (reserve.add(amount).compareTo(target3) <= 0) {
                assertThat(p.items()).as(ctx).allSatisfy(i ->
                        assertThat(i.assetClass()).isEqualTo(AssetClass.RESERVE_LIQUID));
            }

            // 3. Catálogo, quantidades inteiras, custo exato e limite de ativos.
            Set<String> tickers = cat.stream().map(CatalogAsset::ticker).collect(Collectors.toSet());
            assertThat(p.items()).as(ctx).hasSizeLessThanOrEqualTo(maxAssets)
                    .allSatisfy(i -> assertThat(tickers).contains(i.ticker()));
            for (PlanItem i : p.items()) {
                if (i.assetClass().isVariableIncome()) {
                    assertThat(i.quantity().stripTrailingZeros().scale()).as(ctx).isLessThanOrEqualTo(0);
                    assertThat(i.quantity().signum()).as(ctx).isPositive();
                    assertThat(i.amount()).as(ctx).isEqualByComparingTo(i.quantity().multiply(i.unitPrice()));
                } else {
                    assertThat(i.quantity()).as(ctx).isNull();
                }
            }

            // 4. Teto setorial (regra de convergência).
            Map<String, BigDecimal> sectorBefore = new HashMap<>();
            BigDecimal rvBefore = BigDecimal.ZERO;
            for (Holding h : holdings) {
                if (h.assetClass().isVariableIncome()) {
                    sectorBefore.merge(h.sector(), h.marketValue(), BigDecimal::add);
                    rvBefore = rvBefore.add(h.marketValue());
                }
            }
            Map<String, BigDecimal> sectorNow = new HashMap<>(sectorBefore);
            BigDecimal rvNow = rvBefore;
            int needed = BigDecimal.ONE.divide(cap, 0, RoundingMode.CEILING).intValue();
            for (PlanItem i : p.items()) {
                if (!i.assetClass().isVariableIncome()) {
                    continue;
                }
                BigDecimal sv = sectorNow.getOrDefault(i.sector(), BigDecimal.ZERO);
                if (rvNow.signum() > 0 && cap.compareTo(BigDecimal.ONE) < 0) {
                    assertThat(sv.divide(rvNow, 10, RoundingMode.HALF_EVEN)).as(ctx + " setor já no teto")
                            .isLessThan(cap);
                }
                sectorNow.merge(i.sector(), i.amount(), BigDecimal::add);
                rvNow = rvNow.add(i.amount());
                long sectorsAfter = sectorNow.values().stream().filter(v -> v.signum() > 0).count();
                if (sectorsAfter >= needed && cap.compareTo(BigDecimal.ONE) < 0) {
                    assertThat(sectorNow.get(i.sector())).as(ctx + " setor acima do teto após o aporte")
                            .isLessThanOrEqualTo(cap.multiply(rvNow));
                }
            }
        }
    }
}
