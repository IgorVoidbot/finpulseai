package com.finpulse.engine.cashflow;

import com.finpulse.engine.cashflow.CashflowModel.BillDefinition;
import com.finpulse.engine.cashflow.CashflowModel.CardAccount;
import com.finpulse.engine.cashflow.CashflowModel.CheckingAccount;
import com.finpulse.engine.cashflow.CashflowModel.Tx;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Snapshot imutável com tudo o que o motor de Saldo Livre precisa (PRD §4.1).
 *
 * @param today                 data de referência (nunca {@code LocalDate.now()} dentro do motor)
 * @param payday                dia do pagamento do salário (1–31)
 * @param checkingAccounts      contas que compõem S (somente CHECKING; reserva nunca entra)
 * @param cards                 cartões de crédito com ciclo
 * @param bills                 contas fixas ativas
 * @param transactions          transações de todas as contas cobrindo pelo menos os últimos 150 dias
 * @param historyStart          data da transação mais antiga do usuário, ou {@code null} se não houver
 * @param monthlyEstimates      estimativas mensais do onboarding por categoria essencial (podem faltar)
 * @param essentialCategories   categorias que compõem V
 * @param safetyFloor           piso da margem de segurança (B_min)
 * @param safetyPercent         percentual da margem sobre F + C + V (p), entre 0 e 1
 */
public record SafeToInvestInput(
        LocalDate today,
        int payday,
        List<CheckingAccount> checkingAccounts,
        List<CardAccount> cards,
        List<BillDefinition> bills,
        List<Tx> transactions,
        LocalDate historyStart,
        Map<TransactionCategory, BigDecimal> monthlyEstimates,
        Set<TransactionCategory> essentialCategories,
        BigDecimal safetyFloor,
        BigDecimal safetyPercent) {

    public SafeToInvestInput {
        Objects.requireNonNull(today, "today");
        Objects.requireNonNull(safetyFloor, "safetyFloor");
        Objects.requireNonNull(safetyPercent, "safetyPercent");
        if (payday < 1 || payday > 31) {
            throw new IllegalArgumentException("payday deve estar entre 1 e 31");
        }
        if (safetyPercent.signum() < 0 || safetyPercent.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("safetyPercent deve estar entre 0 e 1");
        }
        if (safetyFloor.signum() < 0) {
            throw new IllegalArgumentException("safetyFloor não pode ser negativo");
        }
        checkingAccounts = List.copyOf(checkingAccounts);
        cards = List.copyOf(cards);
        bills = List.copyOf(bills);
        transactions = List.copyOf(transactions);
        monthlyEstimates = monthlyEstimates.isEmpty()
                ? Map.of() : Map.copyOf(new EnumMap<>(monthlyEstimates));
        essentialCategories = essentialCategories.isEmpty()
                ? Set.of() : Set.copyOf(EnumSet.copyOf(essentialCategories));
    }
}
