package com.finpulse.engine.allocation;

import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** Snapshots e resultado do alocador (Java puro). */
public final class AllocationModel {

    private AllocationModel() {
    }

    /** Alocação-alvo por classe, em frações que somam 1. */
    public record TargetAllocation(BigDecimal fixedIncome, BigDecimal equity, BigDecimal reits) {
        public TargetAllocation {
            Objects.requireNonNull(fixedIncome);
            Objects.requireNonNull(equity);
            Objects.requireNonNull(reits);
            if (fixedIncome.add(equity).add(reits).compareTo(BigDecimal.ONE) != 0) {
                throw new IllegalArgumentException("alocação-alvo deve somar 1");
            }
        }

        BigDecimal of(AssetClass c) {
            return switch (c) {
                case FIXED_INCOME -> fixedIncome;
                case EQUITY -> equity;
                case REIT -> reits;
                case RESERVE_LIQUID -> BigDecimal.ZERO;
            };
        }
    }

    /** Posição atual a valor de mercado (renda fixa a custo). Reserva de emergência não entra aqui. */
    public record Holding(String ticker, AssetClass assetClass, String sector, BigDecimal marketValue) {
    }

    /**
     * Ativo disponível para compra hoje. {@code unitPrice} obrigatório para renda variável (sem cotação → o
     * chamador não envia o ativo) e nulo para renda fixa (aporte por valor).
     */
    public record CatalogAsset(String ticker, String name, AssetClass assetClass, String sector, int priority,
            BigDecimal unitPrice) {
    }

    public record AllocationInput(
            BigDecimal amount,
            BigDecimal minContribution,
            BigDecimal essentialMonthly,
            int reserveMonths,
            BigDecimal reserveBalance,
            TargetAllocation target,
            List<Holding> holdings,
            List<CatalogAsset> catalog,
            BigDecimal sectorCap,
            int maxAssetsPerContribution) {

        public AllocationInput {
            holdings = List.copyOf(holdings);
            catalog = List.copyOf(catalog);
            if (sectorCap.signum() <= 0 || sectorCap.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("sectorCap deve estar em (0, 1]");
            }
            if (maxAssetsPerContribution < 1) {
                throw new IllegalArgumentException("maxAssetsPerContribution deve ser ≥ 1");
            }
        }
    }

    /** Regras do PRD §4.2 disparadas na montagem do plano (base da explicação por templates). */
    public enum Rule {
        /** Valor abaixo do mínimo: nenhum plano. */
        R0_BELOW_MINIMUM,
        /** Reserva abaixo da meta: aporte vai para renda fixa de liquidez diária. */
        R1_RESERVE_FIRST,
        /** Reserva completa (ou excedente): rateio por classe conforme a alocação-alvo da carteira. */
        R2_TARGET_ALLOCATION,
        /** Algum ativo/setor foi pulado por já estar no teto setorial. */
        R3_SECTOR_CAP,
        /** Algum valor não comprou nem 1 cota: ficou em liquidez, acumulando para o próximo aporte. */
        R4_ACCUMULATING,
        /** Limite de ativos por aporte atingido: o restante ficou em liquidez. */
        R5_MAX_ASSETS
    }

    public record PlanItem(String ticker, String name, AssetClass assetClass, String sector, BigDecimal amount,
            BigDecimal quantity, BigDecimal unitPrice) {
    }

    /**
     * Plano de aporte. Invariante: {@code Σ items.amount + leftover == amount} exatamente.
     *
     * @param leftover          valor que fica em liquidez diária (resíduos de centavos, cotas que não couberam)
     * @param leftoverTicker    ativo de liquidez sugerido para a sobra (o primeiro RESERVE_LIQUID do catálogo)
     * @param accumulatingFor   ativos para os quais a sobra está "juntando" (R4)
     */
    public record RecommendationPlan(
            BigDecimal amount,
            List<Rule> rules,
            List<PlanItem> items,
            BigDecimal leftover,
            String leftoverTicker,
            List<String> accumulatingFor,
            BigDecimal reserveTarget,
            BigDecimal reserveBalance,
            BigDecimal reserveGapAfter) {
    }
}
