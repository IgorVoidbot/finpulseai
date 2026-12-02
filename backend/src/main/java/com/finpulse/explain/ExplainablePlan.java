package com.finpulse.explain;

import com.finpulse.engine.allocation.AllocationModel.Rule;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.portfolio.AssetClass;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Snapshot <b>anônimo</b> do plano de hoje, única entrada da camada de explicação (PRD §4.4 e §7).
 *
 * <p>Não carrega nada que identifique o usuário: sem id, nome, e-mail, nomes de contas/cartões, descrições de
 * transação nem as mensagens dos avisos (que citam nomes de contas), só os códigos. Os ativos vêm do catálogo
 * curado. É este record que será serializado para o LLM opcional (S5-02) e usado como chave do cache.
 *
 * @param amount            Saldo Livre de hoje (valor do aporte)
 * @param minContribution   valor mínimo de aporte do perfil (R0)
 * @param reserveMonths     meses de gastos essenciais da meta da reserva
 * @param targetFixedIncome alocação-alvo em renda fixa (fração)
 * @param sectorCap         teto setorial da renda variável (fração, R3)
 * @param warnings          códigos dos avisos do Saldo Livre, sem as mensagens
 */
public record ExplainablePlan(
        BigDecimal amount,
        BigDecimal minContribution,
        List<Rule> rules,
        List<Item> items,
        BigDecimal leftover,
        String leftoverTicker,
        List<String> accumulatingFor,
        BigDecimal reserveTarget,
        BigDecimal reserveBalance,
        BigDecimal reserveGapAfter,
        BigDecimal essentialMonthly,
        int reserveMonths,
        BigDecimal targetFixedIncome,
        BigDecimal targetEquity,
        BigDecimal targetReits,
        BigDecimal sectorCap,
        int maxAssetsPerContribution,
        List<WarningCode> warnings) {

    public ExplainablePlan {
        Objects.requireNonNull(amount);
        rules = List.copyOf(rules);
        items = List.copyOf(items);
        accumulatingFor = List.copyOf(accumulatingFor);
        warnings = List.copyOf(warnings);
    }

    /** Item do plano. {@code quantity}/{@code unitPrice} só existem para renda variável. */
    public record Item(String ticker, String name, AssetClass assetClass, BigDecimal amount, BigDecimal quantity,
            BigDecimal unitPrice, boolean priceStale) {
    }
}
