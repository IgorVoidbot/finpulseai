package com.finpulse.plan;

import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown;
import com.finpulse.engine.projection.ProjectionModel.ProjectionResult;
import com.finpulse.explain.Explanation;
import com.finpulse.market.IndicatorService.Indicators;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class PlanDtos {

    private PlanDtos() {
    }

    public static final String DISCLAIMER = "Conteúdo educacional. Não é recomendação de investimento. "
            + "Os ativos citados são exemplos ilustrativos da classe. Rentabilidade passada ou simulada não "
            + "garante resultado futuro. Avalie com um profissional certificado.";

    /** Com {@code status = INDETERMINATE}, {@code safeToInvest} é {@code null} e {@code reasons} diz o que falta. */
    public record SafeBalanceSummary(BigDecimal safeToInvest, LocalDate nextPayday, int daysRemaining,
            List<SafeBalanceBreakdown.Warning> warnings, SafeBalanceBreakdown.Status status,
            List<SafeBalanceBreakdown.Reason> reasons) {

        static SafeBalanceSummary of(SafeBalanceBreakdown b) {
            return new SafeBalanceSummary(b.safeToInvest(), b.nextPayday(), b.daysRemaining(), b.warnings(),
                    b.status(), b.reasons());
        }
    }

    public record PlanItemView(String ticker, String name, String description, AssetClass assetClass,
            String sector, BigDecimal amount, BigDecimal quantity, BigDecimal unitPrice, boolean priceStale) {
    }

    public record PlanView(BigDecimal amount, List<Rule> rules, List<PlanItemView> items, BigDecimal leftover,
            String leftoverTicker, List<String> accumulatingFor, BigDecimal reserveTarget, BigDecimal reserveBalance,
            BigDecimal reserveGapAfter, BigDecimal essentialMonthly) {
    }

    public record MarketInfo(Indicators indicators, List<String> staleQuotes, List<String> unavailableQuotes,
            String warning) {
    }

    /**
     * Com o Saldo Livre indeterminado (PRD §12.2), {@code plan}, {@code simulatedMonthlyContribution},
     * {@code projection}, {@code market} e {@code explanation} são {@code null}: nada derivado do Saldo Livre.
     */
    public record PlanResponse(LocalDate today, SafeBalanceSummary safeBalance, PlanView plan,
            BigDecimal simulatedMonthlyContribution, ProjectionResult projection, MarketInfo market,
            Explanation explanation, String disclaimer) {
    }
}
