package com.finpulse.engine.cashflow;

import com.finpulse.engine.cashflow.BillReconciler.PendingBill;
import com.finpulse.engine.cashflow.CardInvoiceCalculator.CardInvoice;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.CheckingAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.AverageBasis;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.BalanceItem;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.EssentialItem;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Reason;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.ReasonCode;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.SafetyMarginBasis;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Status;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.Warning;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown.WarningCode;
import com.finpulse.shared.money.Money;
import com.finpulse.shared.time.BankingCalendar;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * [INOVAÇÃO 1] Motor de Saldo Livre Real (PRD §4.1). Java puro, determinístico e sem efeitos colaterais.
 *
 * <pre>
 * SafeToInvest = max(0, S − (F + C + V + B))
 *   S = Σ saldos CHECKING
 *   F = faturas com vencimento em [início do ciclo, próximo salário] ainda não pagas
 *   C = contas fixas com vencimento no mesmo intervalo ainda não pagas; as do cartão, pela fatura em que caem,
 *       até haver compra no cartão que as comprove (BillReconciler)
 *   V = Σ média diária da categoria essencial × D
 *   B = max(piso, p × (F + C + V))
 *   D = dias de hoje (exclusivo) até o próximo salário efetivo (inclusivo)
 * </pre>
 *
 * Categoria essencial sem histórico nem estimativa (critério I3 do PRD §12.2): V é desconhecido e o resultado sai
 * {@code INDETERMINATE}, com {@code safeToInvest = null} e um motivo por categoria.
 */
public final class SafeToInvestEngine {

    static final int FULL_HISTORY_DAYS = 30;
    static final int MIN_HISTORY_DAYS = 14;
    static final int STALE_BALANCE_DAYS = 3;
    static final int CARD_RECENT_DAYS = 30;
    private static final BigDecimal THIRTY = BigDecimal.valueOf(30);
    private static final DateTimeFormatter BR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final BankingCalendar calendar;
    private final BillReconciler billReconciler;
    private final CardInvoiceCalculator invoiceCalculator;

    public SafeToInvestEngine(BankingCalendar calendar, BillReconciler billReconciler,
            CardInvoiceCalculator invoiceCalculator) {
        this.calendar = calendar;
        this.billReconciler = billReconciler;
        this.invoiceCalculator = invoiceCalculator;
    }

    public SafeToInvestEngine() {
        this(new BankingCalendar(), new BillReconciler(), new CardInvoiceCalculator());
    }

    public SafeBalanceBreakdown calculate(SafeToInvestInput in) {
        LocalDate today = in.today();
        LocalDate nextPayday = calendar.nextPayday(today, in.payday());
        LocalDate cycleStart = calendar.previousPayday(today, in.payday());
        int days = Math.toIntExact(ChronoUnit.DAYS.between(today, nextPayday));
        List<Warning> warnings = new ArrayList<>();

        // S — saldo disponível
        List<BalanceItem> balances = new ArrayList<>();
        BigDecimal available = Money.ZERO;
        for (CheckingAccount acc : in.checkingAccounts()) {
            BigDecimal balance = Money.normalize(acc.balance());
            balances.add(new BalanceItem(acc.id(), acc.name(), balance, acc.balanceAsOf()));
            available = available.add(balance);
            if (acc.balanceAsOf().isBefore(today.minusDays(STALE_BALANCE_DAYS))) {
                warnings.add(new Warning(WarningCode.STALE_BALANCE,
                        "O saldo de \"" + acc.name() + "\" não é atualizado desde "
                                + acc.balanceAsOf().format(BR_DATE) + ". Atualize para um cálculo preciso.", null));
            }
        }
        if (in.checkingAccounts().isEmpty()) {
            warnings.add(new Warning(WarningCode.NO_CHECKING_ACCOUNT,
                    "Cadastre sua conta corrente e o saldo atual para calcular o Saldo Livre.", null));
        }

        // F — faturas
        List<CardInvoice> invoices = invoiceCalculator.invoicesInCycle(in.cards(), in.transactions(), cycleStart,
                nextPayday, today);
        BigDecimal invoicesTotal = Money.ZERO;
        for (CardInvoice inv : invoices) {
            invoicesTotal = invoicesTotal.add(inv.pending());
            if (inv.open()) {
                warnings.add(new Warning(WarningCode.OPEN_INVOICE,
                        "A fatura de \"" + inv.cardName() + "\" (vence em " + inv.dueDate().format(BR_DATE)
                                + ") ainda está aberta: novas compras no crédito reduzem este Saldo Livre.",
                        inv.pending()));
            }
            if (inv.overdue()) {
                warnings.add(new Warning(WarningCode.OVERDUE_INVOICE,
                        "A fatura de \"" + inv.cardName() + "\" venceu em " + inv.dueDate().format(BR_DATE)
                                + " e não identificamos o pagamento.", inv.pending()));
            }
        }

        // R-36, mitigação até a S7-07/S7-10 (critério L5): cartão sem compras recentes não comprova a fatura (F pode
        // estar subestimado). As contas fixas no cartão entram em C até haver compra que as comprove (BillReconciler).
        List<String> cardsWithoutData = new ArrayList<>();
        for (CardAccount card : in.cards()) {
            if (!hasRecentPurchase(card, in.transactions(), today)) {
                cardsWithoutData.add(card.name());
            }
        }
        boolean hasCardBills = in.bills().stream().anyMatch(b -> b.paidByCard());

        // C — contas fixas
        List<PendingBill> bills = billReconciler.pending(in.bills(), in.transactions(), cycleStart, nextPayday,
                today, in.cards());
        BigDecimal billsTotal = Money.ZERO;
        for (PendingBill bill : bills) {
            billsTotal = billsTotal.add(bill.amount());
            if (bill.overdue()) {
                warnings.add(new Warning(WarningCode.OVERDUE_BILL,
                        "\"" + bill.name() + "\" venceu em " + bill.dueDate().format(BR_DATE)
                                + " e não identificamos o pagamento.", bill.amount()));
            }
        }

        // O aviso só promete que as contas no cartão entram em C quando alguma de fato entrou.
        Set<UUID> cardBillIds = new HashSet<>();
        in.bills().stream().filter(b -> b.paidByCard()).forEach(b -> cardBillIds.add(b.id()));
        boolean cardBillsInC = bills.stream().anyMatch(p -> cardBillIds.contains(p.billId()));
        for (String name : cardsWithoutData) {
            warnings.add(new Warning(WarningCode.CARD_WITHOUT_RECENT_DATA,
                    "Não há compras do cartão \"" + name + "\" nos últimos " + CARD_RECENT_DAYS
                            + " dias: a fatura pode estar subestimada. Importe a fatura do cartão."
                            + (cardBillsInC ? " As contas fixas no cartão entram como compromisso até a compra delas aparecer no cartão." : ""),
                    null));
        }
        if (hasCardBills && in.cards().isEmpty()) {
            warnings.add(new Warning(WarningCode.CARD_BILL_WITHOUT_CARD,
                    "Há contas fixas no cartão, mas nenhum cartão cadastrado: elas entram como compromisso.", null));
        }

        // V — gastos variáveis essenciais
        List<EssentialItem> essentials = essentials(in, days, warnings);
        List<Reason> reasons = new ArrayList<>();
        for (EssentialItem item : essentials) {
            if (item.basis() == AverageBasis.NO_DATA) {
                reasons.add(new Reason(ReasonCode.ESSENTIAL_WITHOUT_DATA,
                        "Falta saber quanto você gasta por mês com " + label(item.category()) + ".", item.category()));
            }
        }
        BigDecimal knownSubtotal = invoicesTotal.add(billsTotal);
        if (!reasons.isEmpty()) {
            return indeterminate(in, today, nextPayday, cycleStart, days, available, balances, invoicesTotal, invoices,
                    billsTotal, bills, essentials, knownSubtotal, warnings, reasons);
        }
        BigDecimal essentialTotal = Money.ZERO;
        for (EssentialItem item : essentials) {
            essentialTotal = essentialTotal.add(item.projected());
        }

        // B — margem de segurança
        BigDecimal subtotal = knownSubtotal.add(essentialTotal);
        BigDecimal percentMargin = Money.normalize(subtotal.multiply(in.safetyPercent(), Money.MC));
        BigDecimal floor = Money.normalize(in.safetyFloor());
        boolean floorWins = floor.compareTo(percentMargin) >= 0;
        BigDecimal margin = floorWins ? floor : percentMargin;

        BigDecimal totalCommitments = subtotal.add(margin);
        BigDecimal difference = available.subtract(totalCommitments);
        BigDecimal safe = difference.max(Money.ZERO);
        if (difference.signum() < 0) {
            warnings.add(new Warning(WarningCode.COMMITMENTS_EXCEED_BALANCE,
                    "Seus compromissos até o próximo salário superam o saldo em " + brl(difference.negate())
                            + ". Evite novos gastos não essenciais.", difference.negate()));
        }

        return new SafeBalanceBreakdown(today, nextPayday, cycleStart, days, available, balances, invoicesTotal,
                invoices, billsTotal, bills, essentialTotal, essentials, margin,
                floorWins ? SafetyMarginBasis.FLOOR : SafetyMarginBasis.PERCENT, totalCommitments, safe, warnings,
                Status.COMPUTED, List.of());
    }

    /**
     * Critério I3 do PRD §12.2 (antecipado da S7-10): com uma categoria essencial sem histórico nem estimativa, V é
     * desconhecido, então V, B, o total e o Saldo Livre saem {@code null}. Na dúvida, nenhum número acionável.
     * Se os compromissos já conhecidos mais a menor margem possível superam o saldo, o déficit mínimo é avisado:
     * V ≥ 0 e B ≥ max(piso, p × (F + C)), então esse déficit é certo.
     */
    private static SafeBalanceBreakdown indeterminate(SafeToInvestInput in, LocalDate today, LocalDate nextPayday,
            LocalDate cycleStart, int days, BigDecimal available, List<BalanceItem> balances, BigDecimal invoicesTotal,
            List<CardInvoice> invoices, BigDecimal billsTotal, List<PendingBill> bills, List<EssentialItem> essentials,
            BigDecimal knownSubtotal, List<Warning> warnings, List<Reason> reasons) {
        BigDecimal minimumMargin = Money.normalize(in.safetyFloor())
                .max(Money.normalize(knownSubtotal.multiply(in.safetyPercent(), Money.MC)));
        BigDecimal minimumDeficit = knownSubtotal.add(minimumMargin).subtract(available);
        if (minimumDeficit.signum() > 0) {
            warnings.add(new Warning(WarningCode.COMMITMENTS_EXCEED_BALANCE,
                    "Seus compromissos já conhecidos até o próximo salário superam o saldo em pelo menos "
                            + brl(minimumDeficit) + ", sem contar os gastos essenciais que faltam informar."
                            + " Evite novos gastos não essenciais.", minimumDeficit));
        }
        return new SafeBalanceBreakdown(today, nextPayday, cycleStart, days, available, balances, invoicesTotal,
                invoices, billsTotal, bills, null, essentials, null, null, null, null, warnings,
                Status.INDETERMINATE, List.copyOf(reasons));
    }

    private List<EssentialItem> essentials(SafeToInvestInput in, int days, List<Warning> warnings) {
        LocalDate today = in.today();
        long historyDays = in.historyStart() == null || in.historyStart().isAfter(today)
                ? 0 : ChronoUnit.DAYS.between(in.historyStart(), today) + 1;
        AverageBasis basis;
        LocalDate windowStart;
        BigDecimal divisor;
        if (historyDays >= FULL_HISTORY_DAYS) {
            basis = AverageBasis.HISTORY;
            windowStart = today.minusDays(FULL_HISTORY_DAYS - 1L);
            divisor = THIRTY;
        } else if (historyDays >= MIN_HISTORY_DAYS) {
            basis = AverageBasis.PARTIAL_HISTORY;
            windowStart = in.historyStart();
            divisor = BigDecimal.valueOf(historyDays);
        } else {
            basis = AverageBasis.ESTIMATE;
            windowStart = null;
            divisor = THIRTY;
            warnings.add(new Warning(WarningCode.SHORT_HISTORY,
                    "Menos de " + MIN_HISTORY_DAYS + " dias de histórico: usando as estimativas do seu cadastro.",
                    null));
        }

        List<EssentialItem> items = new ArrayList<>();
        boolean estimateFloorApplied = false;
        for (TransactionCategory category : TransactionCategory.values()) {
            if (!in.essentialCategories().contains(category)) {
                continue;
            }
            // D-07: a projeção sai de base × D ÷ dias da base, arredondada uma vez no total (R-37).
            BigDecimal base;
            int baseDays;
            AverageBasis itemBasis = basis;
            if (basis == AverageBasis.ESTIMATE) {
                BigDecimal estimate = in.monthlyEstimates().get(category);
                baseDays = FULL_HISTORY_DAYS;
                if (estimate == null) {
                    // I3: desconhecido não é zero. Sem base, a categoria sai sem valores (PRD §12.2).
                    warnings.add(new Warning(WarningCode.MISSING_ESTIMATE,
                            "Sem histórico nem estimativa para " + label(category)
                                    + ". Informe uma estimativa no seu perfil.", null));
                    items.add(new EssentialItem(category, null, days, null, AverageBasis.NO_DATA, null, baseDays));
                    continue;
                } else {
                    base = estimate;
                }
            } else {
                base = spent(in.transactions(), category, windowStart, today);
                baseDays = divisor.intValueExact();
                // R-04/R-38, mitigação até a S7-05: a cobertura do histórico não é comprovada (um extrato com uma
                // transação antiga abre a janela sem provar que os gastos do período foram registrados). Na dúvida,
                // menos Saldo Livre: a média do histórico nunca fica abaixo da estimativa declarada. As taxas são
                // comparadas exatas (sem arredondar), senão 99,90 ÷ 30 e 100,00 ÷ 30 empatariam em 3,33.
                BigDecimal estimate = in.monthlyEstimates().get(category);
                if (estimate != null) {
                    BigDecimal estimatedRate = estimate.divide(THIRTY, Money.MC);
                    BigDecimal historyRate = base.divide(divisor, Money.MC);
                    if (estimatedRate.compareTo(historyRate) > 0) {
                        base = estimate;
                        baseDays = FULL_HISTORY_DAYS;
                        itemBasis = AverageBasis.ESTIMATE;
                        estimateFloorApplied = true;
                    }
                }
            }
            BigDecimal baseDaysDecimal = BigDecimal.valueOf(baseDays);
            BigDecimal daily = Money.normalize(base.divide(baseDaysDecimal, Money.MC));
            BigDecimal projected = Money.normalize(
                    base.multiply(BigDecimal.valueOf(days)).divide(baseDaysDecimal, Money.MC));
            items.add(new EssentialItem(category, daily, days, projected, itemBasis, Money.normalize(base), baseDays));
        }
        if (basis == AverageBasis.PARTIAL_HISTORY) {
            warnings.add(new Warning(WarningCode.PARTIAL_HISTORY,
                    "Média de gastos calculada com " + historyDays + " dias de histórico (o ideal são 30)."
                            + (estimateFloorApplied
                                    ? " Onde a média ficou abaixo da sua estimativa, usamos a estimativa." : ""),
                    null));
        }
        return items;
    }

    /** Compra (saída que não é pagamento de fatura; estorno não conta) no cartão em [hoje − 29, hoje]. */
    private static boolean hasRecentPurchase(CardAccount card, List<Tx> txs, LocalDate today) {
        LocalDate from = today.minusDays(CARD_RECENT_DAYS - 1L);
        return txs.stream().anyMatch(t -> t.accountId().equals(card.id())
                && t.category() != TransactionCategory.CREDIT_CARD_PAYMENT && t.amount().signum() < 0
                && !t.date().isBefore(from) && !t.date().isAfter(today));
    }

    /** Gasto líquido da categoria na janela (saídas menos estornos), nunca negativo. Todas as contas contam. */
    private static BigDecimal spent(List<Tx> txs, TransactionCategory category, LocalDate from, LocalDate to) {
        BigDecimal net = BigDecimal.ZERO;
        for (Tx t : txs) {
            if (t.category() == category && !t.date().isBefore(from) && !t.date().isAfter(to)) {
                net = net.add(t.amount());
            }
        }
        return net.negate().max(BigDecimal.ZERO);
    }

    private static String label(TransactionCategory c) {
        return switch (c) {
            case GROCERIES -> "mercado";
            case MEALS -> "refeições";
            case TRANSPORT -> "transporte";
            case HEALTH -> "saúde";
            default -> c.name().toLowerCase(Locale.ROOT);
        };
    }

    private static String brl(BigDecimal value) {
        NumberFormat f = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        return f.format(value).replace(' ', ' ');
    }
}
