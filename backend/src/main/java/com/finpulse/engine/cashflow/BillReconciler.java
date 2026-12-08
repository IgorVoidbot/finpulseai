package com.finpulse.engine.cashflow;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.shared.money.Money;
import com.finpulse.shared.text.TextNormalizer;
import com.finpulse.shared.time.BankingCalendar;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Determina as contas fixas pendentes do ciclo (termo C do PRD §4.1). Java puro.
 *
 * <p>Regras:
 * <ul>
 *   <li>Ocorrências consideradas: vencimento (dia limitado ao fim do mês, sem antecipação) em
 *       {@code [inícioDoCiclo, próximoSalário]}. Ocorrências já vencidas e não pagas no ciclo também contam
 *       (interpretação conservadora) e são marcadas como {@code overdue}.</li>
 *   <li>Contas cobradas no cartão ({@code paidByCard}) pesam pela fatura em que caem: a cobrança do mês (no dia
 *       de vencimento da conta) entra se a fatura em que ela cai, pelo ciclo de algum cartão cadastrado, vence em
 *       {@code [inícioDoCiclo, próximoSalário]}. Ela só sai de C se houver compra num cartão cadastrado que a
 *       comprove: mesmas regras de valor, janela e palavra-chave abaixo, e a compra cai na mesma fatura que a
 *       cobrança, pelo ciclo daquele cartão (então ela já está em F, ou numa fatura já paga). Sem
 *       comprovação, fica pendente com o vencimento da fatura, nunca vencida nem quitada por saída da corrente.
 *       Com vários cartões, vale o vencimento mais cedo dentro do ciclo (lado seguro). Sem cartão cadastrado, a
 *       ocorrência segue o vencimento da própria conta.</li>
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

    /** Sem cartões cadastrados: contas no cartão seguem o vencimento da própria conta. */
    public List<PendingBill> pending(List<BillDefinition> bills, List<Tx> transactions, LocalDate cycleStart,
            LocalDate nextPayday, LocalDate today) {
        return pending(bills, transactions, cycleStart, nextPayday, today, List.of());
    }

    public List<PendingBill> pending(List<BillDefinition> bills, List<Tx> transactions, LocalDate cycleStart,
            LocalDate nextPayday, LocalDate today, List<CardAccount> cards) {
        record Occurrence(BillDefinition bill, LocalDate due) {
        }
        List<Occurrence> occurrences = new ArrayList<>();
        for (BillDefinition bill : bills) {
            if (bill.paidByCard()) {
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
            int match = findPayment(occ.bill(), occ.due(), candidates, used, today, t -> true);
            if (match >= 0) {
                used.add(match);
            } else {
                pending.add(new PendingBill(occ.bill().id(), occ.bill().name(), occ.due(),
                        Money.normalize(occ.bill().amount()), occ.due().isBefore(today)));
            }
        }
        pending.addAll(pendingOnCard(bills, transactions, cycleStart, nextPayday, today, cards));
        pending.sort(Comparator.comparing(PendingBill::dueDate).thenComparing(PendingBill::billId));
        return pending;
    }

    /** Cobranças de contas no cartão que pesam no ciclo e não têm compra no cartão que as comprove. */
    private static List<PendingBill> pendingOnCard(List<BillDefinition> bills, List<Tx> transactions,
            LocalDate cycleStart, LocalDate nextPayday, LocalDate today, List<CardAccount> cards) {
        record Charge(BillDefinition bill, LocalDate chargedOn, LocalDate invoiceDue) {
        }
        List<Charge> charges = new ArrayList<>();
        for (BillDefinition bill : bills) {
            if (!bill.paidByCard()) {
                continue;
            }
            // O vencimento da fatura cai no máximo dois meses depois do mês da cobrança (um depois do fechamento).
            YearMonth first = cards.isEmpty() ? YearMonth.from(cycleStart) : YearMonth.from(cycleStart).minusMonths(3);
            for (YearMonth m = first; !m.isAfter(YearMonth.from(nextPayday)); m = m.plusMonths(1)) {
                LocalDate chargedOn = BankingCalendar.clampToMonth(m, bill.dueDay());
                LocalDate invoiceDue = null;
                if (cards.isEmpty()) {
                    invoiceDue = chargedOn;
                } else {
                    for (CardAccount card : cards) {
                        LocalDate due = CardInvoiceCalculator.invoiceDueFor(card, chargedOn);
                        if (!due.isBefore(cycleStart) && !due.isAfter(nextPayday)
                                && (invoiceDue == null || due.isBefore(invoiceDue))) {
                            invoiceDue = due;
                        }
                    }
                }
                boolean inCycle = cards.isEmpty()
                        ? !invoiceDue.isBefore(cycleStart) && !invoiceDue.isAfter(nextPayday)
                        : invoiceDue != null;
                if (inCycle) {
                    charges.add(new Charge(bill, chargedOn, invoiceDue));
                }
            }
        }
        charges.sort(Comparator.comparing(Charge::chargedOn).thenComparing(c -> c.bill().id()));

        List<Tx> cardPurchases = transactions.stream()
                .filter(t -> t.accountType() == AccountType.CREDIT_CARD && t.amount().signum() < 0
                        && t.category() != TransactionCategory.CREDIT_CARD_PAYMENT)
                .sorted(Comparator.comparing(Tx::date))
                .toList();
        Map<UUID, CardAccount> cardsById = new HashMap<>();
        cards.forEach(c -> cardsById.put(c.id(), c));
        Set<Integer> used = new HashSet<>();
        List<PendingBill> pending = new ArrayList<>();
        for (Charge charge : charges) {
            // A compra só comprova a cobrança se cair na mesma fatura que ela, pelo ciclo do cartão em que foi feita:
            // a cobrança do mês seguinte (outra fatura) não prova que esta está em F.
            Predicate<Tx> sameInvoice = t -> {
                CardAccount card = cardsById.get(t.accountId());
                return card != null && CardInvoiceCalculator.invoiceDueFor(card, t.date())
                        .equals(CardInvoiceCalculator.invoiceDueFor(card, charge.chargedOn()));
            };
            int match = findPayment(charge.bill(), charge.chargedOn(), cardPurchases, used, today, sameInvoice);
            if (match >= 0) {
                used.add(match);
            } else {
                pending.add(new PendingBill(charge.bill().id(), charge.bill().name(), charge.invoiceDue(),
                        Money.normalize(charge.bill().amount()), false));
            }
        }
        return pending;
    }

    private static int findPayment(BillDefinition bill, LocalDate due, List<Tx> candidates, Set<Integer> used,
            LocalDate today, Predicate<Tx> eligible) {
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
            if (used.contains(i) || t.date().isBefore(from) || t.date().isAfter(today) || !eligible.test(t)) {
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
