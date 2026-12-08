package com.finpulse.engine.cashflow;

import com.finpulse.account.AccountType;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.shared.money.Money;
import com.finpulse.shared.time.BankingCalendar;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Calcula as faturas de cartão que pesam no ciclo atual (termo F do PRD §4.1). Java puro.
 *
 * <p>Modelo de ciclo:
 * <ul>
 *   <li>Fatura do mês M fecha em {@code fechamento(M)} (dia limitado ao fim do mês) e contém as compras em
 *       {@code [fechamento(M−1), fechamento(M))}: compra feita no dia do fechamento cai na fatura seguinte.</li>
 *   <li>Vencimento: no mesmo mês do fechamento se {@code dueDay > closingDay}, senão no mês seguinte.</li>
 *   <li>Total = −Σ(lançamentos da janela), exceto pagamentos de fatura ({@code CREDIT_CARD_PAYMENT}).
 *       Estornos (valores positivos) reduzem o total.</li>
 *   <li>Pagamentos: lançamentos {@code CREDIT_CARD_PAYMENT} positivos na conta do cartão. Se o cartão não tiver
 *       nenhum, e o usuário tiver um único cartão, usa as saídas {@code CREDIT_CARD_PAYMENT} das contas não
 *       cartão. Nunca soma as duas fontes, para não contar o mesmo pagamento duas vezes.</li>
 *   <li>Pagamentos são aplicados da fatura mais antiga para a mais nova, e só a faturas já fechadas na data do
 *       pagamento. Faturas que venceram antes do ciclo entram só para "absorver" seus pagamentos.</li>
 *   <li>Retorna as faturas com vencimento em {@code [inícioDoCiclo, próximoSalário]} e saldo pendente &gt; 0.
 *       Faturas vencidas e não pagas no ciclo continuam contando (conservador) e vêm marcadas.</li>
 * </ul>
 */
public final class CardInvoiceCalculator {

    /** Faturas vencidas até este número de dias antes do ciclo também entram no cálculo, como absorvedoras. */
    static final int ABSORBER_LOOKBACK_DAYS = 40;

    public record CardInvoice(UUID cardId, String cardName, LocalDate closingDate, LocalDate dueDate,
            BigDecimal total, BigDecimal paid, BigDecimal pending, boolean open, boolean overdue) {
    }

    private record Payment(LocalDate date, BigDecimal amount) {
    }

    private static final class Draft {
        final LocalDate closing;
        final LocalDate due;
        final BigDecimal total;
        BigDecimal paid = BigDecimal.ZERO;

        Draft(LocalDate closing, LocalDate due, BigDecimal total) {
            this.closing = closing;
            this.due = due;
            this.total = total;
        }

        BigDecimal remaining() {
            return total.subtract(paid).max(BigDecimal.ZERO);
        }
    }

    public List<CardInvoice> invoicesInCycle(List<CardAccount> cards, List<Tx> transactions, LocalDate cycleStart,
            LocalDate nextPayday, LocalDate today) {
        List<CardInvoice> result = new ArrayList<>();
        for (CardAccount card : cards) {
            result.addAll(forCard(card, cards.size() == 1, transactions, cycleStart, nextPayday, today));
        }
        result.sort(Comparator.comparing(CardInvoice::dueDate).thenComparing(CardInvoice::cardName));
        return result;
    }

    private List<CardInvoice> forCard(CardAccount card, boolean singleCard, List<Tx> transactions,
            LocalDate cycleStart, LocalDate nextPayday, LocalDate today) {
        LocalDate earliestDue = cycleStart.minusDays(ABSORBER_LOOKBACK_DAYS);
        List<Tx> cardTxs = transactions.stream().filter(t -> t.accountId().equals(card.id())).toList();

        List<Draft> drafts = new ArrayList<>();
        YearMonth last = YearMonth.from(nextPayday).plusMonths(1);
        for (YearMonth m = YearMonth.from(earliestDue).minusMonths(2); !m.isAfter(last); m = m.plusMonths(1)) {
            LocalDate closing = BankingCalendar.clampToMonth(m, card.closingDay());
            LocalDate previousClosing = BankingCalendar.clampToMonth(m.minusMonths(1), card.closingDay());
            LocalDate due = card.dueDay() > card.closingDay()
                    ? BankingCalendar.clampToMonth(m, card.dueDay())
                    : BankingCalendar.clampToMonth(m.plusMonths(1), card.dueDay());
            if (due.isBefore(earliestDue) || due.isAfter(nextPayday)) {
                continue;
            }
            BigDecimal sum = BigDecimal.ZERO;
            for (Tx t : cardTxs) {
                if (t.category() != TransactionCategory.CREDIT_CARD_PAYMENT
                        && !t.date().isBefore(previousClosing) && t.date().isBefore(closing)) {
                    sum = sum.add(t.amount());
                }
            }
            drafts.add(new Draft(closing, due, sum.negate().max(BigDecimal.ZERO)));
        }
        drafts.sort(Comparator.comparing((Draft d) -> d.due));

        for (Payment p : payments(card, singleCard, cardTxs, transactions, today)) {
            BigDecimal left = p.amount();
            for (Draft d : drafts) {
                if (left.signum() <= 0) {
                    break;
                }
                if (d.closing.isAfter(p.date()) || d.remaining().signum() == 0) {
                    continue;
                }
                BigDecimal applied = left.min(d.remaining());
                d.paid = d.paid.add(applied);
                left = left.subtract(applied);
            }
        }

        List<CardInvoice> invoices = new ArrayList<>();
        for (Draft d : drafts) {
            BigDecimal pending = d.remaining();
            if (d.due.isBefore(cycleStart) || pending.signum() == 0) {
                continue;
            }
            invoices.add(new CardInvoice(card.id(), card.name(), d.closing, d.due, Money.normalize(d.total),
                    Money.normalize(d.paid), Money.normalize(pending), d.closing.isAfter(today),
                    d.due.isBefore(today)));
        }
        return invoices;
    }

    /**
     * Vencimento da fatura em que cai uma compra feita em {@code purchase}, pelo mesmo modelo de ciclo de
     * {@link #invoicesInCycle}: compra no dia do fechamento vai para a fatura seguinte.
     */
    static LocalDate invoiceDueFor(CardAccount card, LocalDate purchase) {
        YearMonth month = YearMonth.from(purchase);
        YearMonth closingMonth = purchase.isBefore(BankingCalendar.clampToMonth(month, card.closingDay()))
                ? month : month.plusMonths(1);
        return card.dueDay() > card.closingDay()
                ? BankingCalendar.clampToMonth(closingMonth, card.dueDay())
                : BankingCalendar.clampToMonth(closingMonth.plusMonths(1), card.dueDay());
    }

    private static List<Payment> payments(CardAccount card, boolean singleCard, List<Tx> cardTxs,
            List<Tx> allTxs, LocalDate today) {
        List<Payment> cardSide = cardTxs.stream()
                .filter(t -> t.category() == TransactionCategory.CREDIT_CARD_PAYMENT && t.amount().signum() > 0)
                .filter(t -> !t.date().isAfter(today))
                .map(t -> new Payment(t.date(), t.amount()))
                .sorted(Comparator.comparing(Payment::date))
                .toList();
        boolean cardHasAnyPayment = cardTxs.stream()
                .anyMatch(t -> t.category() == TransactionCategory.CREDIT_CARD_PAYMENT);
        if (cardHasAnyPayment || !singleCard) {
            return cardSide;
        }
        return allTxs.stream()
                .filter(t -> t.accountType() != AccountType.CREDIT_CARD)
                .filter(t -> t.category() == TransactionCategory.CREDIT_CARD_PAYMENT && t.amount().signum() < 0)
                .filter(t -> !t.date().isAfter(today))
                .map(t -> new Payment(t.date(), t.amount().negate()))
                .sorted(Comparator.comparing(Payment::date))
                .toList();
    }
}
