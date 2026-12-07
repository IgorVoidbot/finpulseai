package com.finpulse.engine.cashflow;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.shared.money.Money;
import com.finpulse.shared.text.TextNormalizer;
import com.finpulse.shared.time.BankingCalendar;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Determina as contas fixas pendentes do ciclo (termo C do PRD §4.1). Java puro.
 *
 * <p>Regras:
 * <ul>
 *   <li>Ocorrências consideradas: vencimento (dia limitado ao fim do mês, sem antecipação) em
 *       {@code [inícioDoCiclo, próximoSalário]}. Ocorrências já vencidas e não pagas no ciclo também contam
 *       (interpretação conservadora) e são marcadas como {@code overdue}.</li>
 *   <li>Contas cobradas no cartão ({@code paidByCard}) são ignoradas: já estão na fatura. Exceção (mitigação do
 *       R-36): sem dados recentes de cartão, o chamador pede que elas entrem em C, sempre pendentes, nunca vencidas
 *       nem quitadas por saída da corrente.</li>
 *   <li>Uma ocorrência está paga se existir saída fora do cartão com valor dentro de ±5% do valor da conta,
 *       data em {@code [vencimento − 20 dias, hoje]} e descrição contendo a palavra-chave (palavra inteira).
 *       Cada transação quita no máximo uma ocorrência (ordem cronológica de vencimento).</li>
 * </ul>
 */
public final class BillReconciler {

    static final BigDecimal TOLERANCE = new BigDecimal("0.05");
    static final int LOOKBACK_DAYS = 20;

    /** Ocorrência de conta fixa ainda não paga. */
    public record PendingBill(UUID billId, String name, LocalDate dueDate, BigDecimal amount, boolean overdue) {
    }

    public List<PendingBill> pending(List<BillDefinition> bills, List<Tx> transactions, LocalDate cycleStart,
            LocalDate nextPayday, LocalDate today) {
        return pending(bills, transactions, cycleStart, nextPayday, today, false);
    }

    /** @param includeCardBills conta também as contas cobradas no cartão (fatura sem dados que as comprovem). */
    public List<PendingBill> pending(List<BillDefinition> bills, List<Tx> transactions, LocalDate cycleStart,
            LocalDate nextPayday, LocalDate today, boolean includeCardBills) {
        record Occurrence(BillDefinition bill, LocalDate due) {
        }
        List<Occurrence> occurrences = new ArrayList<>();
        for (BillDefinition bill : bills) {
            if (bill.paidByCard() && !includeCardBills) {
                continue;
            }
            for (YearMonth m = YearMonth.from(cycleStart); !m.isAfter(YearMonth.from(nextPayday)); m = m.plusMonths(1)) {
                LocalDate due = BankingCalendar.clampToMonth(m, bill.dueDay());
                if (!due.isBefore(cycleStart) && !due.isAfter(nextPayday)) {
                    occurrences.add(new Occurrence(bill, due));
                }
            }
        }
        occurrences.sort(Comparator.comparing(Occurrence::due).thenComparing(o -> o.bill().id()));

        List<Tx> candidates = transactions.stream()
                .filter(t -> t.accountType() != AccountType.CREDIT_CARD && t.amount().signum() < 0)
                .sorted(Comparator.comparing(Tx::date))
                .toList();
        Set<Integer> used = new HashSet<>();
        List<PendingBill> pending = new ArrayList<>();
        for (Occurrence occ : occurrences) {
            if (occ.bill().paidByCard()) {
                // Paga no cartão: nunca é quitada por saída da corrente nem fica "vencida" (não há o que pagar na
                // conta). Fica pendente até o ciclo virar, como estimativa conservadora da fatura sem dados.
                pending.add(new PendingBill(occ.bill().id(), occ.bill().name(), occ.due(),
                        Money.normalize(occ.bill().amount()), false));
                continue;
            }
            int match = findPayment(occ.bill(), occ.due(), candidates, used, today);
            if (match >= 0) {
                used.add(match);
            } else {
                pending.add(new PendingBill(occ.bill().id(), occ.bill().name(), occ.due(),
                        Money.normalize(occ.bill().amount()), occ.due().isBefore(today)));
            }
        }
        return pending;
    }

    private static int findPayment(BillDefinition bill, LocalDate due, List<Tx> candidates, Set<Integer> used,
            LocalDate today) {
        String keyword = TextNormalizer.normalize(
                bill.matchKeyword() != null && !bill.matchKeyword().isBlank() ? bill.matchKeyword() : bill.name());
        if (keyword.isEmpty()) {
            return -1;
        }
        BigDecimal min = bill.amount().multiply(BigDecimal.ONE.subtract(TOLERANCE), Money.MC);
        BigDecimal max = bill.amount().multiply(BigDecimal.ONE.add(TOLERANCE), Money.MC);
        LocalDate from = due.minusDays(LOOKBACK_DAYS);
        for (int i = 0; i < candidates.size(); i++) {
            Tx t = candidates.get(i);
            if (used.contains(i) || t.date().isBefore(from) || t.date().isAfter(today)) {
                continue;
            }
            BigDecimal paid = t.amount().negate();
            boolean amountMatches = paid.compareTo(min) >= 0 && paid.compareTo(max) <= 0;
            boolean descriptionMatches = (" " + t.normalizedDescription() + " ").contains(" " + keyword + " ");
            if (amountMatches && descriptionMatches) {
                return i;
            }
        }
        return -1;
    }
}
