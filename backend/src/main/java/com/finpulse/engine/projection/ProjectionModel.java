package com.finpulse.engine.projection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Entrada e saída do simulador de microaportes (Java puro). Taxas em FRAÇÃO (0.15 = 15%). */
public final class ProjectionModel {

    private ProjectionModel() {
    }

    /** Taxas reais anuais dos cenários de renda variável (antes de impostos). */
    public record EquityScenarios(BigDecimal pessimisticReal, BigDecimal baseReal, BigDecimal optimisticReal) {
    }

    /**
     * @param startDate           data do primeiro aporte (os seguintes ocorrem no mesmo dia dos meses seguintes)
     * @param monthlyContribution aporte mensal recorrente
     * @param horizonsMonths      horizontes de resgate (padrão 12, 36, 60)
     * @param cdiAnnual           CDI anual (série SGS 12 anualizada por 252 dias úteis)
     * @param percentOfCdi        percentual do CDI do produto de renda fixa (1.00 = 100%)
     * @param selicAnnual         meta Selic anual (gatilho da regra da poupança)
     * @param trMonthly           TR mensal (0 como simplificação documentada)
     * @param inflationAnnual     expectativa de IPCA anual usada para deflacionar (Fisher)
     */
    public record ProjectionInput(
            LocalDate startDate,
            BigDecimal monthlyContribution,
            List<Integer> horizonsMonths,
            BigDecimal cdiAnnual,
            BigDecimal percentOfCdi,
            BigDecimal selicAnnual,
            BigDecimal trMonthly,
            BigDecimal inflationAnnual,
            EquityScenarios equity) {

        public ProjectionInput {
            Objects.requireNonNull(startDate);
            Objects.requireNonNull(monthlyContribution);
            if (monthlyContribution.signum() < 0) {
                throw new IllegalArgumentException("aporte mensal não pode ser negativo");
            }
            horizonsMonths = List.copyOf(horizonsMonths);
            if (horizonsMonths.isEmpty() || horizonsMonths.stream().anyMatch(h -> h < 1 || h > 600)) {
                throw new IllegalArgumentException("horizontes devem estar entre 1 e 600 meses");
            }
            if (inflationAnnual.compareTo(BigDecimal.ONE.negate()) <= 0) {
                throw new IllegalArgumentException("inflação deve ser maior que −100%");
            }
        }
    }

    /** Valor em reais correntes (nominal) e em reais de hoje (real, deflacionado pela inflação esperada). */
    public record Value(BigDecimal nominal, BigDecimal real) {
    }

    /** Renda fixa: bruto, IR regressivo (lote a lote, só sobre o lucro) e líquido. */
    public record FixedIncomeValue(BigDecimal gross, BigDecimal incomeTax, BigDecimal net, BigDecimal netReal) {
    }

    public record EquityValue(Value pessimistic, Value base, Value optimistic) {
    }

    public record Horizon(int months, LocalDate redemptionDate, BigDecimal invested, Value checkingAccount,
            Value savings, FixedIncomeValue fixedIncome, EquityValue equityBeforeTax) {
    }

    /** Taxas efetivamente usadas (exibidas ao usuário para auditabilidade). */
    public record Assumptions(BigDecimal fixedIncomeMonthly, BigDecimal savingsMonthly, boolean savingsSelicRule,
            BigDecimal inflationMonthly, BigDecimal equityPessimisticNominalAnnual, BigDecimal equityBaseNominalAnnual,
            BigDecimal equityOptimisticNominalAnnual, BigDecimal fixedIncomeRealAnnual) {
    }

    public record ProjectionResult(Assumptions assumptions, List<Horizon> horizons) {
    }
}
