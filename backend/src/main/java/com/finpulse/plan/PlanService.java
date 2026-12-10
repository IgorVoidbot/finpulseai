package com.finpulse.plan;

import com.finpulse.account.Account;
import com.finpulse.account.AccountRepository;
import com.finpulse.account.AccountType;
import com.finpulse.bill.RecurringBill;
import com.finpulse.bill.RecurringBillRepository;
import com.finpulse.cashflow.CashflowService;
import com.finpulse.engine.allocation.AllocationModel.AllocationInput;
import com.finpulse.engine.allocation.AllocationModel.CatalogAsset;
import com.finpulse.engine.allocation.AllocationModel.Holding;
import com.finpulse.engine.allocation.AllocationModel.RecommendationPlan;
import com.finpulse.engine.allocation.AllocationModel.TargetAllocation;
import com.finpulse.engine.allocation.RiskFirstAllocator;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown;
import com.finpulse.engine.projection.CompoundSimulator;
import com.finpulse.engine.projection.ProjectionModel.EquityScenarios;
import com.finpulse.engine.projection.ProjectionModel.ProjectionInput;
import com.finpulse.engine.projection.ProjectionModel.ProjectionResult;
import com.finpulse.explain.ExplainablePlan;
import com.finpulse.explain.ExplanationService;
import com.finpulse.market.IndicatorService;
import com.finpulse.market.IndicatorService.Indicators;
import com.finpulse.market.MarketDataUnavailableException;
import com.finpulse.market.QuoteService;
import com.finpulse.market.QuoteService.Quote;
import com.finpulse.plan.PlanDtos.MarketInfo;
import com.finpulse.plan.PlanDtos.PlanItemView;
import com.finpulse.plan.PlanDtos.PlanResponse;
import com.finpulse.plan.PlanDtos.PlanView;
import com.finpulse.plan.PlanDtos.SafeBalanceSummary;
import com.finpulse.portfolio.Asset;
import com.finpulse.portfolio.AssetRepository;
import com.finpulse.portfolio.PortfolioPosition;
import com.finpulse.portfolio.PortfolioPositionRepository;
import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.money.Money;
import com.finpulse.user.FinancialProfile;
import com.finpulse.user.FinancialProfileRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Orquestra o plano diário: Saldo Livre → mercado → alocador → simulador (PRD §9.1). */
@Service
@EnableConfigurationProperties(PlanProperties.class)
public class PlanService {

    private static final BigDecimal DAYS_PER_MONTH = BigDecimal.valueOf(30);

    private final CashflowService cashflow;
    private final FinancialProfileRepository profiles;
    private final AccountRepository accounts;
    private final RecurringBillRepository bills;
    private final AssetRepository assets;
    private final PortfolioPositionRepository positions;
    private final QuoteService quotes;
    private final IndicatorService indicators;
    private final PlanProperties props;
    private final ExplanationService explanations;
    private final TransactionTemplate readOnlyTx;
    private final Clock clock;
    private final RiskFirstAllocator allocator = new RiskFirstAllocator();
    private final CompoundSimulator simulator = new CompoundSimulator();

    public PlanService(CashflowService cashflow, FinancialProfileRepository profiles, AccountRepository accounts,
            RecurringBillRepository bills, AssetRepository assets, PortfolioPositionRepository positions,
            QuoteService quotes, IndicatorService indicators, PlanProperties props, ExplanationService explanations,
            PlatformTransactionManager txManager, Clock clock) {
        this.clock = clock;
        this.readOnlyTx = new TransactionTemplate(txManager);
        this.readOnlyTx.setReadOnly(true);
        this.explanations = explanations;
        this.cashflow = cashflow;
        this.profiles = profiles;
        this.accounts = accounts;
        this.bills = bills;
        this.assets = assets;
        this.positions = positions;
        this.quotes = quotes;
        this.indicators = indicators;
        this.props = props;
    }

    /**
     * Plano de hoje. Leituras e motores rodam numa transação só de leitura. A explicação (que pode chamar o LLM,
     * até o timeout) roda <b>depois</b>, fora da transação, para não segurar conexão do pool durante a chamada.
     */
    public PlanResponse today(UUID userId, BigDecimal requestedMonthly) {
        Computed c = readOnlyTx.execute(status -> compute(userId, requestedMonthly));
        PlanResponse r = c.response();
        if (c.explainable() == null) {
            return r;
        }
        return new PlanResponse(r.today(), r.safeBalance(), r.plan(), r.simulatedMonthlyContribution(),
                r.projection(), r.market(), explanations.explain(userId, c.explainable()), r.disclaimer());
    }

    /** Plano sem a explicação + o snapshot anônimo que a gera ({@code null} quando não há plano). */
    private record Computed(PlanResponse response, ExplainablePlan explainable) {
    }

    private Computed compute(UUID userId, BigDecimal requestedMonthly) {
        SafeBalanceBreakdown balance = cashflow.safeBalance(userId);
        FinancialProfile profile = profiles.findById(userId)
                .orElseThrow(() -> new NotFoundException("Perfil não encontrado."));
        if (balance.status() == SafeBalanceBreakdown.Status.INDETERMINATE) {
            // PRD §12.2 (INSUFFICIENT): sem plano, alocação, projeção nem explicação; nem cotações nem indicadores
            // são consultados. Só o estado e os motivos.
            return new Computed(new PlanResponse(balance.today(), SafeBalanceSummary.of(balance), null, null, null,
                    null, null, PlanDtos.DISCLAIMER), null);
        }

        BigDecimal reserveBalance = accounts.findAllByUserIdOrderByCreatedAtAsc(userId).stream()
                .filter(a -> a.getType() == AccountType.RESERVE).map(Account::getBalance)
                .reduce(Money.ZERO, BigDecimal::add);
        BigDecimal essentialMonthly = essentialMonthly(balance, userId, profile);

        List<Asset> catalog = assets.findAllByActiveTrueOrderByAssetClassAscPriorityAsc();
        Map<String, Asset> byTicker = catalog.stream().collect(Collectors.toMap(Asset::getTicker, Function.identity()));
        List<String> quoted = catalog.stream().filter(a -> a.getKind().isQuoted()).map(Asset::getTicker).toList();
        Map<String, Quote> prices = quotes.quotes(quoted);

        List<CatalogAsset> available = new ArrayList<>();
        for (Asset a : catalog) {
            if (!a.getKind().isQuoted()) {
                available.add(new CatalogAsset(a.getTicker(), a.getName(), a.getAssetClass(), a.getSector(),
                        a.getPriority(), null));
            } else if (prices.containsKey(a.getTicker())) {
                available.add(new CatalogAsset(a.getTicker(), a.getName(), a.getAssetClass(), a.getSector(),
                        a.getPriority(), prices.get(a.getTicker()).price()));
            }
        }
        List<Holding> holdings = new ArrayList<>();
        for (PortfolioPosition p : positions.findAllByUserId(userId)) {
            Asset a = byTicker.get(p.getTicker());
            if (a == null) {
                continue;
            }
            Quote q = prices.get(p.getTicker());
            BigDecimal value = p.getQuantity() != null && q != null
                    ? Money.normalize(p.getQuantity().multiply(q.price())) : p.getTotalCost();
            holdings.add(new Holding(p.getTicker(), a.getAssetClass(), a.getSector(), value));
        }

        RecommendationPlan plan = allocator.allocate(new AllocationInput(balance.safeToInvest(),
                profile.getMinContribution(), essentialMonthly, profile.getReserveMonths(), reserveBalance,
                new TargetAllocation(profile.getTargetFixedIncome(), profile.getTargetEquity(),
                        profile.getTargetReits()),
                holdings, available, props.sectorCap(), props.maxAssetsPerContribution()));

        BigDecimal monthly = requestedMonthly != null ? Money.normalize(requestedMonthly)
                : balance.safeToInvest().max(profile.getMinContribution());
        Indicators ind = null;
        ProjectionResult projection = null;
        String marketWarning = null;
        try {
            ind = indicators.current();
            projection = simulator.simulate(new ProjectionInput(balance.today(), monthly, props.horizonsMonths(),
                    ind.cdi().value(), BigDecimal.ONE, ind.selic().value(), BigDecimal.ZERO,
                    props.inflationExpectation(), new EquityScenarios(props.equityRealRates().get(0),
                    props.equityRealRates().get(1), props.equityRealRates().get(2))));
            if (ind.anyStale()) {
                marketWarning = "Indicadores do Banco Central desatualizados: usando o último valor conhecido.";
            }
        } catch (MarketDataUnavailableException e) {
            marketWarning = "Simulação indisponível: não foi possível obter Selic/CDI agora.";
        }

        List<String> stale = prices.values().stream().filter(Quote::stale).map(Quote::ticker).sorted().toList();
        List<String> unavailable = quoted.stream().filter(t -> !prices.containsKey(t)).sorted().toList();
        if (marketWarning == null && !unavailable.isEmpty()) {
            marketWarning = "Alguns ativos estão sem cotação e ficaram fora do plano: " + String.join(", ", unavailable);
        }

        PlanView view = toView(plan, byTicker, prices, essentialMonthly);
        ExplainablePlan explainable = toExplainable(view, balance, profile);

        return new Computed(new PlanResponse(balance.today(),
                SafeBalanceSummary.of(balance),
                view, monthly, projection, new MarketInfo(ind, stale, unavailable, marketWarning),
                null, PlanDtos.DISCLAIMER), explainable);
    }

    /**
     * Simulação leve para o slider (S4-05): só indicadores (cache de 24h) + simulador. Não consulta cotações
     * (Brapi), não recalcula o Saldo Livre nem o plano.
     */
    public ProjectionResult simulate(BigDecimal monthlyContribution) {
        Indicators ind = indicators.current();
        return simulator.simulate(new ProjectionInput(LocalDate.now(clock), Money.normalize(monthlyContribution),
                props.horizonsMonths(), ind.cdi().value(), BigDecimal.ONE, ind.selic().value(), BigDecimal.ZERO,
                props.inflationExpectation(), new EquityScenarios(props.equityRealRates().get(0),
                props.equityRealRates().get(1), props.equityRealRates().get(2))));
    }

    /**
     * Gasto essencial mensal para a meta da reserva = Σ (base × 30 ÷ dias da base) das categorias essenciais +
     * contas fixas ativas, arredondado só no total (D-07: a média diária arredondada não entra na conta).
     * Sem nenhum dado, usa o salário líquido (conservador: a reserva nunca fica com meta zero).
     */
    private BigDecimal essentialMonthly(SafeBalanceBreakdown balance, UUID userId, FinancialProfile profile) {
        BigDecimal variable = balance.essentials().stream()
                .map(e -> e.baseAmount().multiply(DAYS_PER_MONTH).divide(BigDecimal.valueOf(e.baseDays()), Money.MC))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal fixed = bills.findAllByUserIdAndActiveTrue(userId).stream().map(RecurringBill::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = Money.normalize(variable.add(fixed));
        if (total.signum() == 0 && profile.getNetSalary() != null) {
            return Money.normalize(profile.getNetSalary());
        }
        return total;
    }

    /** Snapshot anônimo para a explicação: só dados do plano e do catálogo, avisos apenas pelo código. */
    private ExplainablePlan toExplainable(PlanView v, SafeBalanceBreakdown balance, FinancialProfile profile) {
        List<ExplainablePlan.Item> items = v.items().stream().map(i -> new ExplainablePlan.Item(i.ticker(), i.name(),
                i.assetClass(), i.amount(), i.quantity(), i.unitPrice(), i.priceStale())).toList();
        return new ExplainablePlan(v.amount(), profile.getMinContribution(), v.rules(), items, v.leftover(),
                v.leftoverTicker(), v.accumulatingFor(), v.reserveTarget(), v.reserveBalance(), v.reserveGapAfter(),
                v.essentialMonthly(), profile.getReserveMonths(), profile.getTargetFixedIncome(),
                profile.getTargetEquity(), profile.getTargetReits(), props.sectorCap(),
                props.maxAssetsPerContribution(),
                balance.warnings().stream().map(SafeBalanceBreakdown.Warning::code).toList());
    }

    private static PlanView toView(RecommendationPlan p, Map<String, Asset> byTicker, Map<String, Quote> prices,
            BigDecimal essentialMonthly) {
        List<PlanItemView> items = p.items().stream().map(i -> {
            Asset a = byTicker.get(i.ticker());
            Quote q = prices.get(i.ticker());
            return new PlanItemView(i.ticker(), i.name(), a == null ? "" : a.getDescription(), i.assetClass(),
                    i.sector(), i.amount(), i.quantity(), i.unitPrice(), q != null && q.stale());
        }).toList();
        return new PlanView(p.amount(), p.rules(), items, p.leftover(), p.leftoverTicker(), p.accumulatingFor(),
                p.reserveTarget(), p.reserveBalance(), p.reserveGapAfter(), essentialMonthly);
    }
}
