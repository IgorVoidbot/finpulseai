package com.finpulse.engine.projection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finpulse.engine.projection.ProjectionModel.EquityScenarios;
import com.finpulse.engine.projection.ProjectionModel.Horizon;
import com.finpulse.engine.projection.ProjectionModel.ProjectionInput;
import com.finpulse.engine.projection.ProjectionModel.ProjectionResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Valores esperados de uma implementação independente em Python {@code decimal} (precisão 34), escrita a partir
 * das regras do PRD §4.3 e não deste código (script em src/test/resources/reference/compound_simulator_reference.py).
 * Cenário: aporte de R$ 100,00 todo dia 10 a partir de 10/03/2026; CDI 14,899981% a.a. (100%); Selic 15%;
 * IPCA esperado 4%; renda variável real 0% / 4% / 8%.
 */
class CompoundSimulatorTest {

    private final CompoundSimulator sim = new CompoundSimulator();

    private static ProjectionInput input(String selic) {
        return new ProjectionInput(LocalDate.of(2026, 3, 10), new BigDecimal("100.00"), List.of(12, 36, 60),
                new BigDecimal("0.14899981"), new BigDecimal("1.00"), new BigDecimal(selic), BigDecimal.ZERO,
                new BigDecimal("0.04"), new EquityScenarios(BigDecimal.ZERO, new BigDecimal("0.04"),
                new BigDecimal("0.08")));
    }

    @ParameterizedTest(name = "{0} meses")
    @CsvSource({
            // meses, investido, conta real, poupança, RF bruto, IR, RF líquido, líquido real, pess, base, base real, otim
            "12, 1200.00, 1153.85, 1239.72, 1294.80, 19.03, 1275.77, 1226.70, 1225.84, 1252.40, 1204.24, 1278.66",
            "36, 3600.00, 3200.39, 3953.28, 4491.90, 144.99, 4346.91, 3864.39, 3826.60, 4072.14, 3620.12, 4327.98",
            "60, 6000.00, 4931.56, 7011.89, 8712.73, 418.11, 8294.62, 6817.57, 6639.57, 7370.83, 6058.29, 8174.93"
    })
    void matchesIndependentReference(int months, String invested, String checkingReal, String savings,
            String gross, String tax, String net, String netReal, String pess, String base, String baseReal,
            String opt) {
        ProjectionResult r = sim.simulate(input("0.15"));
        Horizon h = r.horizons().stream().filter(x -> x.months() == months).findFirst().orElseThrow();

        assertThat(h.invested()).isEqualByComparingTo(invested);
        assertThat(h.checkingAccount().nominal()).isEqualByComparingTo(invested); // dinheiro parado não rende
        assertThat(h.checkingAccount().real()).isEqualByComparingTo(checkingReal); // e perde para a inflação
        assertThat(h.savings().nominal()).isEqualByComparingTo(savings);
        assertThat(h.fixedIncome().gross()).isEqualByComparingTo(gross);
        assertThat(h.fixedIncome().incomeTax()).isEqualByComparingTo(tax);
        assertThat(h.fixedIncome().net()).isEqualByComparingTo(net);
        assertThat(h.fixedIncome().netReal()).isEqualByComparingTo(netReal);
        assertThat(h.equityBeforeTax().pessimistic().nominal()).isEqualByComparingTo(pess);
        assertThat(h.equityBeforeTax().base().nominal()).isEqualByComparingTo(base);
        assertThat(h.equityBeforeTax().base().real()).isEqualByComparingTo(baseReal);
        assertThat(h.equityBeforeTax().optimistic().nominal()).isEqualByComparingTo(opt);
        assertThat(h.redemptionDate()).isEqualTo(LocalDate.of(2026, 3, 10).plusMonths(months));
    }

    @Test
    void fixedIncomeMonthlyRateUses252And21BusinessDays() {
        // (1 + ((1,14899981)^(1/252) − 1))^21 − 1 = 1,1641561069% a.m.
        assertThat(sim.simulate(input("0.15")).assumptions().fixedIncomeMonthly())
                .isEqualByComparingTo("0.0116415611");
    }

    @Test
    void savingsRuleTriggersAtEightAndAHalfPercentSelic() {
        // Selic = 8,5% (inclusive) → 70% × 8,5% = 5,95% a.a. mensalizado = 0,48280425% a.m.
        var atTrigger = sim.simulate(input("0.085")).assumptions();
        assertThat(atTrigger.savingsSelicRule()).isTrue();
        assertThat(atTrigger.savingsMonthly()).isEqualByComparingTo("0.0048280425");
        // Acima de 8,5% → 0,5% a.m. fixo (+ TR = 0).
        var above = sim.simulate(input("0.0851")).assumptions();
        assertThat(above.savingsSelicRule()).isFalse();
        assertThat(above.savingsMonthly()).isEqualByComparingTo("0.0050000000");
    }

    @ParameterizedTest(name = "{0} dias → {1}")
    @CsvSource({"1, 0.225", "180, 0.225", "181, 0.20", "360, 0.20", "361, 0.175", "720, 0.175", "721, 0.15",
            "1825, 0.15"})
    void regressiveIncomeTaxBrackets(long days, String rate) {
        assertThat(CompoundSimulator.incomeTaxRate(days)).isEqualByComparingTo(rate);
    }

    @Test
    void fisherConvertsRealToNominal() {
        // (1 + 4%)(1 + 4%) − 1 = 8,16%
        assertThat(CompoundSimulator.fisherNominal(new BigDecimal("0.04"), new BigDecimal("0.04")))
                .isEqualByComparingTo("0.0816");
        assertThat(sim.simulate(input("0.15")).assumptions().equityBaseNominalAnnual())
                .isEqualByComparingTo("0.0816000000");
    }

    @Test
    void taxOnlyOnProfitAndLotsHaveTheirOwnAge() {
        // Horizonte de 1 mês: único lote com 31 dias (10/03 → 10/04) → 22,5% sobre o lucro.
        var one = new ProjectionInput(LocalDate.of(2026, 3, 10), new BigDecimal("1000.00"), List.of(1),
                new BigDecimal("0.14899981"), BigDecimal.ONE, new BigDecimal("0.15"), BigDecimal.ZERO,
                new BigDecimal("0.04"), new EquityScenarios(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        var h = sim.simulate(one).horizons().getFirst();
        // Lucro = 1000 × 1,16415611% = 11,64; IR = 22,5% × 11,6415... = 2,62
        assertThat(h.fixedIncome().gross()).isEqualByComparingTo("1011.64");
        assertThat(h.fixedIncome().incomeTax()).isEqualByComparingTo("2.62");
        assertThat(h.fixedIncome().net()).isEqualByComparingTo("1009.02");
    }

    @Test
    void zeroContributionAndValidation() {
        var zero = new ProjectionInput(LocalDate.of(2026, 3, 10), BigDecimal.ZERO, List.of(12),
                new BigDecimal("0.15"), BigDecimal.ONE, new BigDecimal("0.15"), BigDecimal.ZERO,
                new BigDecimal("0.04"), new EquityScenarios(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        var h = sim.simulate(zero).horizons().getFirst();
        assertThat(h.fixedIncome().net()).isEqualByComparingTo("0.00");
        assertThat(h.savings().nominal()).isEqualByComparingTo("0.00");

        assertThatThrownBy(() -> new ProjectionInput(LocalDate.of(2026, 3, 10), new BigDecimal("-1"), List.of(12),
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                new EquityScenarios(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProjectionInput(LocalDate.of(2026, 3, 10), BigDecimal.ONE, List.of(0),
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                new EquityScenarios(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
