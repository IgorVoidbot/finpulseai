package com.finpulse.engine.cashflow;

import com.finpulse.engine.cashflow.BillReconciler.PendingBill;
import com.finpulse.engine.cashflow.CardInvoiceCalculator.CardInvoice;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Resultado auditável do motor de Saldo Livre: cada termo da fórmula com as parcelas que o compõem.
 * Todos os valores monetários têm escala 2, e cada total é a soma exata das parcelas exibidas.
 *
 * <pre>safeToInvest = max(0, availableBalance − (invoicesTotal + billsTotal + essentialTotal + safetyMargin))</pre>
 *
 * <p>Com {@code status = INDETERMINATE} (PRD §12.2, critério I3), {@code safeToInvest}, {@code essentialTotal},
 * {@code safetyMargin}, {@code safetyMarginBasis} e {@code totalCommitments} são {@code null}: desconhecido não é
 * zero. Os componentes conhecidos (saldo, faturas e contas fixas) continuam com valor, e {@code reasons} diz o que
 * falta.
 */
public record SafeBalanceBreakdown(
        LocalDate today,
        LocalDate nextPayday,
        LocalDate cycleStart,
        int daysRemaining,
        BigDecimal availableBalance,
        List<BalanceItem> balances,
        BigDecimal invoicesTotal,
        List<CardInvoice> invoices,
        BigDecimal billsTotal,
        List<PendingBill> bills,
        BigDecimal essentialTotal,
        List<EssentialItem> essentials,
        BigDecimal safetyMargin,
        SafetyMarginBasis safetyMarginBasis,
        BigDecimal totalCommitments,
        BigDecimal safeToInvest,
        List<Warning> warnings,
        Status status,
        List<Reason> reasons) {

    /** PRD §12.2: calculado (zero ou positivo) ou indeterminado ({@code safeToInvest = null}). */
    public enum Status { COMPUTED, INDETERMINATE }

    /**
     * Motivo que impede o cálculo (código estável + texto). {@code category} identifica a categoria essencial quando
     * o motivo é dela; senão, {@code null}.
     */
    public record Reason(ReasonCode code, String message, TransactionCategory category) {
    }

    public enum ReasonCode {
        /**
         * Critério I3 do PRD §12.2: categoria essencial sem histórico suficiente e sem estimativa informada
         * (estimativa ausente ≠ estimativa zero informada). Antecipado da S7-10 em 10/12/2026.
         */
        ESSENTIAL_WITHOUT_DATA
    }

    public record BalanceItem(UUID accountId, String name, BigDecimal balance, LocalDate balanceAsOf) {
    }

    /**
     * Projeção de uma categoria essencial (D-07): {@code projected = normalize(baseAmount × days ÷ baseDays)}, com
     * arredondamento só no total. {@code baseAmount} é o gasto líquido na janela do histórico ou a estimativa mensal,
     * e {@code baseDays} é o tamanho dessa janela (30 para a estimativa). {@code dailyAverage} é só informativa
     * (≈ {@code baseAmount ÷ baseDays}, arredondada) e não entra na conta. Com {@code basis = NO_DATA},
     * {@code dailyAverage}, {@code projected} e {@code baseAmount} são {@code null}.
     */
    public record EssentialItem(TransactionCategory category, BigDecimal dailyAverage, int days,
            BigDecimal projected, AverageBasis basis, BigDecimal baseAmount, int baseDays) {
    }

    public enum AverageBasis {
        /** Últimos 30 dias de histórico. */
        HISTORY,
        /** Entre 14 e 29 dias de histórico: média sobre os dias disponíveis. */
        PARTIAL_HISTORY,
        /**
         * Estimativa mensal declarada / 30: com menos de 14 dias de histórico ou, até a S7-05, quando a média do
         * histórico (de cobertura não comprovada) fica abaixo da estimativa (R-04/R-38).
         */
        ESTIMATE,
        /**
         * Sem histórico suficiente e sem estimativa: valores {@code null} e o resultado fica indeterminado (I3).
         * Antes de 10/12/2026, a projeção era zero.
         */
        NO_DATA
    }

    public enum SafetyMarginBasis { FLOOR, PERCENT }

    public record Warning(WarningCode code, String message, BigDecimal amount) {
    }

    public enum WarningCode {
        NO_CHECKING_ACCOUNT,
        STALE_BALANCE,
        SHORT_HISTORY,
        PARTIAL_HISTORY,
        MISSING_ESTIMATE,
        OVERDUE_BILL,
        OVERDUE_INVOICE,
        /**
         * Cartão sem compras nos últimos 30 dias (ou conta fixa no cartão sem cartão cadastrado): a fatura pode estar
         * subestimada e as contas fixas no cartão entram em C. Mitigação do R-36 até a S7-07/S7-10 (critério L5).
         */
        CARD_WITHOUT_RECENT_DATA,
        /** Conta fixa marcada no cartão sem nenhum cartão cadastrado: entra em C (mitigação do R-36). */
        CARD_BILL_WITHOUT_CARD,
        /** Fatura ainda aberta: novas compras no crédito aumentam F e reduzem o Saldo Livre. */
        OPEN_INVOICE,
        COMMITMENTS_EXCEED_BALANCE
    }
}
