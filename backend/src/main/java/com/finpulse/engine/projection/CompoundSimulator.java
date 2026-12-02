package com.finpulse.engine.projection;

import com.finpulse.engine.projection.ProjectionModel.Assumptions;
import com.finpulse.engine.projection.ProjectionModel.EquityValue;
import com.finpulse.engine.projection.ProjectionModel.FixedIncomeValue;
import com.finpulse.engine.projection.ProjectionModel.Horizon;
import com.finpulse.engine.projection.ProjectionModel.ProjectionInput;
import com.finpulse.engine.projection.ProjectionModel.ProjectionResult;
import com.finpulse.engine.projection.ProjectionModel.Value;
import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * [INOVAÇÃO 3] Simulador honesto de microaportes (PRD §4.3). Java puro, tudo em {@link BigDecimal}.
 *
 * <ul>
 *   <li>Aportes mensais no início de cada mês ({@code start + i meses}); resgate em {@code start + n meses}.</li>
 *   <li><b>Renda fixa:</b> CDI diário = (1+CDI)^(1/252) − 1; diária do produto = CDI diário × %CDI;
 *       mensal = (1 + diária)^21 − 1 (21 dias úteis/mês). <b>IR regressivo lote a lote</b>: cada aporte tem a
 *       sua idade em dias corridos até o resgate (≤180: 22,5%; ≤360: 20%; ≤720: 17,5%; &gt;720: 15%), e o
 *       imposto incide só sobre o lucro daquele lote.</li>
 *   <li><b>Poupança</b> (regra vigente, isenta de IR): se Selic &gt; 8,5% a.a. → 0,5% a.m. + TR; senão
 *       70% da Selic anual mensalizada: (1 + 0,7·Selic)^(1/12) − 1 + TR.</li>
 *   <li><b>Real vs. nominal (Fisher):</b> valor real = nominal ÷ (1+π)^(meses/12). Cenários de renda variável
 *       são dados em taxa real e convertidos: nominal = (1 + real)(1 + π) − 1.</li>
 *   <li><b>Renda variável:</b> três cenários, antes de impostos (isenções de ações e tributação de ETFs/FIIs
 *       variam por produto) — sempre apresentados como faixa, nunca como promessa.</li>
 * </ul>
 * Intermediários em DECIMAL128; arredondamento para centavos só nos valores de saída.
 */
public final class CompoundSimulator {

    static final BigDecimal SAVINGS_SELIC_TRIGGER = new BigDecimal("0.085");
    static final BigDecimal SAVINGS_FIXED_MONTHLY = new BigDecimal("0.005");
    static final BigDecimal SAVINGS_SELIC_SHARE = new BigDecimal("0.70");
    static final int BUSINESS_DAYS_YEAR = 252;
    static final int BUSINESS_DAYS_MONTH = 21;
    private static final int RATE_SCALE = 10;

    public ProjectionResult simulate(ProjectionInput in) {
        BigDecimal cdiDaily = Money.nthRoot(BigDecimal.ONE.add(in.cdiAnnual()), BUSINESS_DAYS_YEAR)
                .subtract(BigDecimal.ONE);
        BigDecimal productDaily = cdiDaily.multiply(in.percentOfCdi(), Money.MC);
        BigDecimal fiMonthly = BigDecimal.ONE.add(productDaily).pow(BUSINESS_DAYS_MONTH, Money.MC)
                .subtract(BigDecimal.ONE);

        boolean selicRule = in.selicAnnual().compareTo(SAVINGS_SELIC_TRIGGER) <= 0;
        BigDecimal savingsMonthly = (selicRule
                ? monthlyFromAnnual(SAVINGS_SELIC_SHARE.multiply(in.selicAnnual(), Money.MC))
                : SAVINGS_FIXED_MONTHLY).add(in.trMonthly());

        BigDecimal inflationFactorMonthly = Money.nthRoot(BigDecimal.ONE.add(in.inflationAnnual()), 12);
        BigDecimal pessNominal = fisherNominal(in.equity().pessimisticReal(), in.inflationAnnual());
        BigDecimal baseNominal = fisherNominal(in.equity().baseReal(), in.inflationAnnual());
        BigDecimal optNominal = fisherNominal(in.equity().optimisticReal(), in.inflationAnnual());
        BigDecimal fiAnnual = BigDecimal.ONE.add(fiMonthly).pow(12, Money.MC).subtract(BigDecimal.ONE);
        BigDecimal fiRealAnnual = BigDecimal.ONE.add(fiAnnual)
                .divide(BigDecimal.ONE.add(in.inflationAnnual()), Money.MC).subtract(BigDecimal.ONE);

        List<Horizon> horizons = new ArrayList<>();
        for (int n : in.horizonsMonths()) {
            LocalDate redemption = in.startDate().plusMonths(n);
            BigDecimal c = in.monthlyContribution();
            BigDecimal invested = c.multiply(BigDecimal.valueOf(n));
            BigDecimal deflator = inflationFactorMonthly.pow(n, Money.MC);

            BigDecimal savings = annuityDue(c, savingsMonthly, n);
            BigDecimal pess = annuityDue(c, monthlyFromAnnual(pessNominal), n);
            BigDecimal base = annuityDue(c, monthlyFromAnnual(baseNominal), n);
            BigDecimal opt = annuityDue(c, monthlyFromAnnual(optNominal), n);

            // Renda fixa lote a lote.
            BigDecimal gross = BigDecimal.ZERO;
            BigDecimal tax = BigDecimal.ZERO;
            for (int i = 0; i < n; i++) {
                LocalDate lotDate = in.startDate().plusMonths(i);
                BigDecimal lotValue = c.multiply(BigDecimal.ONE.add(fiMonthly).pow(n - i, Money.MC), Money.MC);
                BigDecimal profit = lotValue.subtract(c).max(BigDecimal.ZERO);
                long days = ChronoUnit.DAYS.between(lotDate, redemption);
                gross = gross.add(lotValue);
                tax = tax.add(profit.multiply(incomeTaxRate(days), Money.MC));
            }
            BigDecimal grossN = Money.normalize(gross);
            BigDecimal taxN = Money.normalize(tax);
            BigDecimal netN = grossN.subtract(taxN);

            horizons.add(new Horizon(n, redemption, Money.normalize(invested),
                    value(invested, deflator),
                    value(savings, deflator),
                    new FixedIncomeValue(grossN, taxN, netN, Money.normalize(netN.divide(deflator, Money.MC))),
                    new EquityValue(value(pess, deflator), value(base, deflator), value(opt, deflator))));
        }
        Assumptions assumptions = new Assumptions(rate(fiMonthly), rate(savingsMonthly), selicRule,
                rate(inflationFactorMonthly.subtract(BigDecimal.ONE)), rate(pessNominal), rate(baseNominal),
                rate(optNominal), rate(fiRealAnnual));
        return new ProjectionResult(assumptions, horizons);
    }

    /** Alíquota do IR regressivo de renda fixa pelo prazo em dias corridos. */
    static BigDecimal incomeTaxRate(long days) {
        if (days <= 180) {
            return new BigDecimal("0.225");
        }
        if (days <= 360) {
            return new BigDecimal("0.20");
        }
        if (days <= 720) {
            return new BigDecimal("0.175");
        }
        return new BigDecimal("0.15");
    }

    /** Valor futuro de aportes no início de cada mês: c · Σ_{k=1..n} (1+r)^k. */
    static BigDecimal annuityDue(BigDecimal c, BigDecimal monthlyRate, int n) {
        BigDecimal factor = BigDecimal.ONE.add(monthlyRate);
        BigDecimal acc = BigDecimal.ZERO;
        BigDecimal power = BigDecimal.ONE;
        for (int k = 1; k <= n; k++) {
            power = power.multiply(factor, Money.MC);
            acc = acc.add(power, Money.MC);
        }
        return c.multiply(acc, Money.MC);
    }

    static BigDecimal monthlyFromAnnual(BigDecimal annual) {
        return Money.nthRoot(BigDecimal.ONE.add(annual), 12).subtract(BigDecimal.ONE);
    }

    /** Equação de Fisher: (1 + nominal) = (1 + real)(1 + π). */
    static BigDecimal fisherNominal(BigDecimal real, BigDecimal inflation) {
        return BigDecimal.ONE.add(real).multiply(BigDecimal.ONE.add(inflation), Money.MC).subtract(BigDecimal.ONE);
    }

    private static Value value(BigDecimal nominal, BigDecimal deflator) {
        return new Value(Money.normalize(nominal), Money.normalize(nominal.divide(deflator, Money.MC)));
    }

    private static BigDecimal rate(BigDecimal r) {
        return r.setScale(RATE_SCALE, RoundingMode.HALF_EVEN);
    }
}
