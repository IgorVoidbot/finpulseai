package com.finpulse.engine.cashflow;

import com.finpulse.account.AccountType;
import com.finpulse.transaction.TransactionCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Snapshots imutáveis consumidos pelos motores de fluxo de caixa. Java puro: sem Spring, JPA ou I/O.
 * Os serviços de aplicação montam estes records a partir dos repositórios.
 */
public final class CashflowModel {

    private CashflowModel() {
    }

    /** Transação relevante para o cálculo. {@code amount} assinado: negativo = saída. */
    public record Tx(UUID accountId, AccountType accountType, LocalDate date, BigDecimal amount,
            TransactionCategory category, String normalizedDescription) {
        public Tx {
            Objects.requireNonNull(accountId);
            Objects.requireNonNull(accountType);
            Objects.requireNonNull(date);
            Objects.requireNonNull(amount);
            Objects.requireNonNull(category);
            normalizedDescription = normalizedDescription == null ? "" : normalizedDescription;
        }
    }

    /**
     * Conta fixa recorrente.
     *
     * @param paidByCard   {@code true} se é cobrada no cartão: não entra em C (já estará em F) — PRD §4.1
     * @param matchKeyword palavra-chave normalizada para reconciliação; {@code null} → usa o nome normalizado
     */
    public record BillDefinition(UUID id, String name, BigDecimal amount, int dueDay, boolean paidByCard,
            String matchKeyword) {
        public BillDefinition {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            Objects.requireNonNull(amount);
            if (dueDay < 1 || dueDay > 31) {
                throw new IllegalArgumentException("dueDay inválido: " + dueDay);
            }
        }
    }

    /** Cartão de crédito com seu ciclo. */
    public record CardAccount(UUID id, String name, int closingDay, int dueDay) {
        public CardAccount {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
        }
    }

    /** Conta que compõe o saldo disponível S (somente CHECKING). */
    public record CheckingAccount(UUID id, String name, BigDecimal balance, LocalDate balanceAsOf) {
        public CheckingAccount {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            Objects.requireNonNull(balance);
            Objects.requireNonNull(balanceAsOf);
        }
    }
}
