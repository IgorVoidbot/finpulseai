package com.finpulse.explain;

import static com.finpulse.explain.TextFormat.brl;
import static com.finpulse.explain.TextFormat.percent;
import static com.finpulse.explain.TextFormat.quantity;

import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.explain.Explanation.Block;
import com.finpulse.explain.Explanation.BlockKind;
import com.finpulse.explain.Explanation.Source;
import com.finpulse.explain.ExplainablePlan.Item;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Explicação determinística por templates (PRD §4.4, caminho padrão e sempre disponível). Java puro: só escolhe
 * textos pelas regras disparadas e preenche com valores do plano já formatados. Não calcula nada.
 */
public final class TemplateExplainer {

    private final ExplanationTemplates t;

    public TemplateExplainer() {
        this(ExplanationTemplates.loadDefault());
    }

    public TemplateExplainer(ExplanationTemplates templates) {
        this.t = templates;
    }

    public Explanation explain(ExplainablePlan p) {
        return new Explanation(List.of(
                block(BlockKind.WHY, why(p)),
                block(BlockKind.ITEMS, items(p)),
                block(BlockKind.RISKS, risks(p))), Source.TEMPLATE);
    }

    private Block block(BlockKind kind, List<String> paragraphs) {
        return new Block(kind, t.text("block." + kind.name() + ".title"), paragraphs);
    }

    // ---------- Por que este plano? ----------

    private List<String> why(ExplainablePlan p) {
        List<String> out = new ArrayList<>();
        if (p.rules().contains(Rule.R0_BELOW_MINIMUM)) {
            out.add(p.amount().signum() <= 0 ? t.text("why.R0_BELOW_MINIMUM.zero")
                    : t.render("why.R0_BELOW_MINIMUM", Map.of(
                            "amount", brl(p.amount()), "minContribution", brl(p.minContribution()))));
            return out;
        }
        boolean reserveFirst = p.rules().contains(Rule.R1_RESERVE_FIRST);
        boolean gapRemains = p.reserveGapAfter() != null && p.reserveGapAfter().signum() > 0;
        Map<String, String> reserve = Map.of(
                "reserveTarget", brl(p.reserveTarget()),
                "reserveMonths", Integer.toString(p.reserveMonths()),
                "essentialMonthly", brl(p.essentialMonthly()),
                "reserveBalance", brl(p.reserveBalance()),
                "reserveGapAfter", brl(p.reserveGapAfter() == null ? BigDecimal.ZERO : p.reserveGapAfter()));
        if (reserveFirst && gapRemains) {
            out.add(t.render("why.R1_RESERVE_FIRST.building", reserve));
            out.add(t.render("why.R1_RESERVE_FIRST.gap", reserve));
        } else if (reserveFirst) {
            out.add(t.render("why.R1_RESERVE_FIRST.completes", reserve));
            if (!p.rules().contains(Rule.R2_TARGET_ALLOCATION) && reserveExceedsGap(p)) {
                out.add(t.text("why.R1_RESERVE_FIRST.smallRest"));
            }
        }
        if (p.rules().contains(Rule.R2_TARGET_ALLOCATION)) {
            out.add(t.render(reserveFirst ? "why.R2_TARGET_ALLOCATION.afterReserve" : "why.R2_TARGET_ALLOCATION",
                    Map.of("targetFixedIncome", percent(p.targetFixedIncome()),
                            "targetEquity", percent(p.targetEquity()),
                            "targetReits", percent(p.targetReits()))));
        }
        if (p.rules().contains(Rule.R3_SECTOR_CAP)) {
            out.add(t.render("why.R3_SECTOR_CAP", Map.of("sectorCap", percent(p.sectorCap()))));
        }
        if (p.rules().contains(Rule.R4_ACCUMULATING)) {
            // Lista vazia = a classe não tinha nenhum ativo com cotação. Com R3 junto, o ativo "juntando" pode ter
            // sido pulado pelo teto (e não pelo preço): o texto não afirma o motivo.
            if (p.accumulatingFor().isEmpty()) {
                out.add(t.text("why.R4_ACCUMULATING.noQuote"));
            } else {
                Map<String, String> v = Map.of("accumulatingFor",
                        joinPt(p.accumulatingFor().stream().map(tk -> tk + " (exemplo)").toList()));
                out.add(t.render(p.rules().contains(Rule.R3_SECTOR_CAP) ? "why.R4_ACCUMULATING.withCap"
                        : "why.R4_ACCUMULATING", v));
            }
        }
        if (p.rules().contains(Rule.R5_MAX_ASSETS)) {
            out.add(t.render("why.R5_MAX_ASSETS",
                    Map.of("maxAssets", Integer.toString(p.maxAssetsPerContribution()))));
        }
        return out;
    }

    // ---------- O que cada item faz na prática? ----------

    private List<String> items(ExplainablePlan p) {
        List<String> out = new ArrayList<>();
        if (p.items().isEmpty()) {
            out.add(t.text("item.none"));
            return out;
        }
        for (Item i : p.items()) {
            out.add(item(i));
        }
        if (p.leftover() != null && p.leftover().signum() > 0) {
            out.add(p.leftoverTicker() == null
                    ? t.render("item.leftover", Map.of("leftover", brl(p.leftover())))
                    : t.render("item.leftover.ticker",
                            Map.of("leftover", brl(p.leftover()), "leftoverTicker", p.leftoverTicker())));
        }
        return out;
    }

    private String item(Item i) {
        if (i.assetClass().isVariableIncome() && i.quantity() != null && i.unitPrice() != null) {
            boolean one = i.quantity().compareTo(BigDecimal.ONE) == 0;
            return t.render("item." + i.assetClass().name(), Map.of(
                    "quantity", quantity(i.quantity()),
                    "units", t.text(one ? "item.unit.one" : "item.unit.many"),
                    "name", i.name(), "ticker", i.ticker(),
                    "unitPrice", brl(i.unitPrice()), "amount", brl(i.amount())));
        }
        if (i.assetClass().isVariableIncome()) {
            throw new IllegalStateException("item de renda variável sem quantidade/preço: " + i.ticker());
        }
        return t.render("item." + i.assetClass().name(),
                Map.of("amount", brl(i.amount()), "name", i.name(), "ticker", i.ticker()));
    }

    // ---------- Riscos e liquidez ----------

    private List<String> risks(ExplainablePlan p) {
        List<String> out = new ArrayList<>();
        if (p.rules().contains(Rule.R0_BELOW_MINIMUM)) {
            out.add(t.text("risk.none"));
        } else {
            boolean liquid = p.items().stream().anyMatch(i -> i.assetClass() == AssetClass.RESERVE_LIQUID)
                    || (p.leftover() != null && p.leftover().signum() > 0);
            boolean fixed = p.items().stream().anyMatch(i -> i.assetClass() == AssetClass.FIXED_INCOME);
            boolean variable = p.items().stream().anyMatch(i -> i.assetClass().isVariableIncome());
            boolean gapRemains = p.reserveGapAfter() != null && p.reserveGapAfter().signum() > 0;
            if (p.rules().contains(Rule.R1_RESERVE_FIRST) && gapRemains) {
                out.add(t.text("risk.reserveFirst"));
            }
            if (liquid) {
                out.add(t.text("risk.liquid"));
            }
            if (fixed) {
                out.add(t.text("risk.fixedIncome"));
            }
            if (variable) {
                out.add(t.text("risk.variable"));
            }
            if (p.items().stream().anyMatch(Item::priceStale)) {
                out.add(t.text("risk.stalePrice"));
            }
        }
        for (WarningCode w : new LinkedHashSet<>(p.warnings())) {
            out.add(t.text("risk.warning." + w.name()));
        }
        return out;
    }

    /** A reserva recebeu mais do que faltava para a meta (sobra abaixo do mínimo de aporte, R1). Só decide o texto. */
    private static boolean reserveExceedsGap(ExplainablePlan p) {
        BigDecimal toReserve = p.items().stream().filter(i -> i.assetClass() == AssetClass.RESERVE_LIQUID)
                .map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return p.reserveBalance().add(toReserve).compareTo(p.reserveTarget()) > 0;
    }

    /** "A", "A e B", "A, B e C". */
    private static String joinPt(List<String> parts) {
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " e " + parts.getLast();
    }
}
