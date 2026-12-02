package com.finpulse.engine.allocation;

import com.finpulse.engine.allocation.AllocationModel.AllocationInput;
import com.finpulse.engine.allocation.AllocationModel.CatalogAsset;
import com.finpulse.engine.allocation.AllocationModel.Holding;
import com.finpulse.engine.allocation.AllocationModel.PlanItem;
import com.finpulse.engine.allocation.AllocationModel.RecommendationPlan;
import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.portfolio.AssetClass;
import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [INOVAÇÃO 2] Alocador Risco-Primeiro (PRD §4.2). Java puro e determinístico.
 *
 * <ol>
 *   <li><b>R0</b> — valor &lt; mínimo → sem plano.</li>
 *   <li><b>R1</b> — reserva &lt; meta (gasto essencial mensal × meses): o aporte completa a reserva em renda fixa
 *       de liquidez diária. Só o excedente segue adiante (se ≥ mínimo; abaixo disso, também vai para a reserva).</li>
 *   <li><b>R2</b> — rateio por classe para aproximar a carteira consolidada da alocação-alvo: cada classe recebe
 *       proporcionalmente ao seu déficit em relação ao alvo após o aporte (rebalanceamento só com aportes).</li>
 *   <li><b>R3</b> — teto setorial (padrão 25% da renda variável), como regra de convergência: nunca compra setor
 *       que já esteja no teto; prioriza o setor de menor participação; quando houver ≥ ⌈1/teto⌉ setores após a
 *       compra (teto matematicamente atingível), a quantidade é reduzida para o setor não passar do teto.</li>
 *   <li><b>R4</b> — quantidade inteira: {@code floor(valor / preço)}; se não couber nem 1 cota, o valor fica em
 *       liquidez "acumulando" para o ativo.</li>
 *   <li><b>R5</b> — no máximo N ativos por aporte (padrão 3); buckets excedentes ficam em liquidez.</li>
 * </ol>
 *
 * <p><b>Regra de resíduo (conservação exata):</b> os valores por classe são truncados para centavos
 * ({@code ROUND_DOWN}); compras de renda variável custam exatamente {@code quantidade × preço}. Todo resíduo — os
 * centavos do truncamento e o troco das cotas — vai para {@code leftover} (liquidez diária). Assim
 * {@code Σ itens + leftover == valor} vale por construção, sem arredondamento posterior.
 */
public final class RiskFirstAllocator {

    public RecommendationPlan allocate(AllocationInput in) {
        BigDecimal amount = Money.normalize(in.amount().max(BigDecimal.ZERO));
        BigDecimal reserveTarget = Money.normalize(
                in.essentialMonthly().multiply(BigDecimal.valueOf(in.reserveMonths()), Money.MC));
        BigDecimal reserveBalance = Money.normalize(in.reserveBalance());
        CatalogAsset reserveAsset = first(in.catalog(), AssetClass.RESERVE_LIQUID);
        String leftoverTicker = reserveAsset == null ? null : reserveAsset.ticker();

        List<Rule> rules = new ArrayList<>();
        if (amount.compareTo(Money.normalize(in.minContribution())) < 0 || amount.signum() == 0) {
            rules.add(Rule.R0_BELOW_MINIMUM);
            return new RecommendationPlan(amount, rules, List.of(), amount, leftoverTicker, List.of(),
                    reserveTarget, reserveBalance, reserveTarget.subtract(reserveBalance).max(Money.ZERO));
        }
        if (reserveAsset == null) {
            throw new IllegalArgumentException("catálogo sem ativo RESERVE_LIQUID");
        }

        List<PlanItem> items = new ArrayList<>();
        Set<String> accumulating = new LinkedHashSet<>();
        BigDecimal remaining = amount;
        BigDecimal reserveGap = reserveTarget.subtract(reserveBalance).max(Money.ZERO);

        // R1 — reserva primeiro
        BigDecimal toReserve = Money.ZERO;
        if (reserveGap.signum() > 0) {
            rules.add(Rule.R1_RESERVE_FIRST);
            toReserve = remaining.min(reserveGap);
            remaining = remaining.subtract(toReserve);
            if (remaining.signum() > 0 && remaining.compareTo(in.minContribution()) < 0) {
                toReserve = toReserve.add(remaining);
                remaining = Money.ZERO;
            }
            items.add(item(reserveAsset, toReserve, null));
        }
        BigDecimal reserveGapAfter = reserveGap.subtract(toReserve).max(Money.ZERO);
        BigDecimal leftover = Money.ZERO;

        if (remaining.signum() > 0) {
            rules.add(Rule.R2_TARGET_ALLOCATION);
            Map<AssetClass, BigDecimal> shares = classShares(remaining, in);
            BigDecimal allocated = shares.values().stream().reduce(Money.ZERO, BigDecimal::add);
            leftover = leftover.add(remaining.subtract(allocated)); // resíduo de centavos do truncamento

            // Estado da renda variável (para R3), atualizado a cada compra do plano.
            Map<String, BigDecimal> sectorValues = new HashMap<>();
            BigDecimal[] rvTotal = {Money.ZERO};
            for (Holding h : in.holdings()) {
                if (h.assetClass().isVariableIncome()) {
                    sectorValues.merge(h.sector(), h.marketValue(), BigDecimal::add);
                    rvTotal[0] = rvTotal[0].add(h.marketValue());
                }
            }

            for (AssetClass c : List.of(AssetClass.FIXED_INCOME, AssetClass.EQUITY, AssetClass.REIT)) {
                BigDecimal bucket = shares.getOrDefault(c, Money.ZERO);
                if (bucket.signum() == 0) {
                    continue;
                }
                if (items.size() >= in.maxAssetsPerContribution()) {
                    addRule(rules, Rule.R5_MAX_ASSETS);
                    leftover = leftover.add(bucket);
                    continue;
                }
                if (c == AssetClass.FIXED_INCOME) {
                    CatalogAsset fi = first(in.catalog(), AssetClass.FIXED_INCOME);
                    if (fi == null) {
                        leftover = leftover.add(bucket);
                    } else {
                        items.add(item(fi, bucket, null));
                    }
                    continue;
                }
                Purchase p = buyVariable(c, bucket, in, sectorValues, rvTotal, rules);
                if (p == null) {
                    addRule(rules, Rule.R4_ACCUMULATING);
                    CatalogAsset top = rankedCandidates(c, in, sectorValues, rvTotal[0]).stream().findFirst()
                            .orElse(null);
                    if (top != null) {
                        accumulating.add(top.ticker());
                    }
                    leftover = leftover.add(bucket);
                } else {
                    items.add(item(p.asset(), p.cost(), p.quantity()));
                    leftover = leftover.add(bucket.subtract(p.cost()));
                }
            }
        }

        return new RecommendationPlan(amount, rules, items, leftover, leftoverTicker, List.copyOf(accumulating),
                reserveTarget, reserveBalance, reserveGapAfter);
    }

    private record Purchase(CatalogAsset asset, BigDecimal quantity, BigDecimal cost) {
    }

    /** Rateio por déficit em relação ao alvo, truncado para centavos (resíduo tratado pelo chamador). */
    private static Map<AssetClass, BigDecimal> classShares(BigDecimal remaining, AllocationInput in) {
        Map<AssetClass, BigDecimal> current = new EnumMap<>(AssetClass.class);
        for (Holding h : in.holdings()) {
            if (h.assetClass() != AssetClass.RESERVE_LIQUID) {
                current.merge(h.assetClass(), h.marketValue(), BigDecimal::add);
            }
        }
        List<AssetClass> classes = List.of(AssetClass.FIXED_INCOME, AssetClass.EQUITY, AssetClass.REIT);
        BigDecimal totalAfter = remaining;
        for (AssetClass c : classes) {
            totalAfter = totalAfter.add(current.getOrDefault(c, BigDecimal.ZERO));
        }
        Map<AssetClass, BigDecimal> deficits = new EnumMap<>(AssetClass.class);
        BigDecimal sumDeficits = BigDecimal.ZERO;
        for (AssetClass c : classes) {
            BigDecimal d = in.target().of(c).multiply(totalAfter, Money.MC)
                    .subtract(current.getOrDefault(c, BigDecimal.ZERO)).max(BigDecimal.ZERO);
            deficits.put(c, d);
            sumDeficits = sumDeficits.add(d);
        }
        Map<AssetClass, BigDecimal> shares = new EnumMap<>(AssetClass.class);
        if (sumDeficits.signum() == 0) {
            return shares;
        }
        for (AssetClass c : classes) {
            BigDecimal share = remaining.multiply(deficits.get(c), Money.MC).divide(sumDeficits, Money.MC)
                    .setScale(Money.SCALE, RoundingMode.DOWN);
            shares.put(c, share);
        }
        return shares;
    }

    private Purchase buyVariable(AssetClass c, BigDecimal bucket, AllocationInput in,
            Map<String, BigDecimal> sectorValues, BigDecimal[] rvTotal, List<Rule> rules) {
        BigDecimal cap = in.sectorCap();
        int sectorsForCap = BigDecimal.ONE.divide(cap, 0, RoundingMode.CEILING).intValueExact();
        for (CatalogAsset a : rankedCandidates(c, in, sectorValues, rvTotal[0])) {
            BigDecimal sectorValue = sectorValues.getOrDefault(a.sector(), BigDecimal.ZERO);
            boolean capped = cap.compareTo(BigDecimal.ONE) < 0;
            if (capped && rvTotal[0].signum() > 0
                    && sectorValue.divide(rvTotal[0], Money.MC).compareTo(cap) >= 0) {
                addRule(rules, Rule.R3_SECTOR_CAP);
                continue;
            }
            BigDecimal qty = bucket.divide(a.unitPrice(), 0, RoundingMode.DOWN);
            if (qty.signum() == 0) {
                continue;
            }
            long sectorsAfter = sectorValues.entrySet().stream()
                    .filter(e -> e.getValue().signum() > 0 || e.getKey().equals(a.sector())).count();
            if (!sectorValues.containsKey(a.sector())) {
                sectorsAfter++;
            }
            // Teto ≥ 100% equivale a "sem teto" (e evita dividir por 1 − teto = 0).
            if (capped && sectorsAfter >= sectorsForCap) {
                // sectorValue + q·p ≤ cap · (rv + q·p)  ⇔  q ≤ (cap·rv − sectorValue) / (p·(1 − cap))
                BigDecimal maxQty = cap.multiply(rvTotal[0], Money.MC).subtract(sectorValue)
                        .divide(a.unitPrice().multiply(BigDecimal.ONE.subtract(cap), Money.MC), 0, RoundingMode.DOWN)
                        .max(BigDecimal.ZERO);
                if (maxQty.compareTo(qty) < 0) {
                    addRule(rules, Rule.R3_SECTOR_CAP);
                    qty = maxQty;
                }
                if (qty.signum() == 0) {
                    continue;
                }
            }
            BigDecimal cost = qty.multiply(a.unitPrice());
            sectorValues.merge(a.sector(), cost, BigDecimal::add);
            rvTotal[0] = rvTotal[0].add(cost);
            return new Purchase(a, qty, Money.normalize(cost));
        }
        return null;
    }

    /** Candidatos da classe: setor de menor participação primeiro, depois prioridade curada, depois ticker. */
    private static List<CatalogAsset> rankedCandidates(AssetClass c, AllocationInput in,
            Map<String, BigDecimal> sectorValues, BigDecimal rvTotal) {
        return in.catalog().stream()
                .filter(a -> a.assetClass() == c && a.unitPrice() != null && a.unitPrice().signum() > 0)
                .sorted(Comparator
                        .comparing((CatalogAsset a) -> rvTotal.signum() == 0 ? BigDecimal.ZERO
                                : sectorValues.getOrDefault(a.sector(), BigDecimal.ZERO).divide(rvTotal, Money.MC))
                        .thenComparingInt(CatalogAsset::priority)
                        .thenComparing(CatalogAsset::ticker))
                .toList();
    }

    private static CatalogAsset first(List<CatalogAsset> catalog, AssetClass c) {
        return catalog.stream().filter(a -> a.assetClass() == c)
                .min(Comparator.comparingInt(CatalogAsset::priority).thenComparing(CatalogAsset::ticker))
                .orElse(null);
    }

    private static PlanItem item(CatalogAsset a, BigDecimal amount, BigDecimal quantity) {
        return new PlanItem(a.ticker(), a.name(), a.assetClass(), a.sector(), Money.normalize(amount), quantity,
                a.unitPrice() == null ? null : Money.normalize(a.unitPrice()));
    }

    private static void addRule(List<Rule> rules, Rule r) {
        if (!rules.contains(r)) {
            rules.add(r);
        }
    }
}
