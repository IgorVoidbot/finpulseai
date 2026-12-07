package com.finpulse.account;

import com.finpulse.shared.error.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "accounts")
public class Account {

    /** Limite da coluna accounts.balance (NUMERIC(19,2)): 17 dígitos inteiros. */
    static final BigDecimal BALANCE_LIMIT = new BigDecimal("99999999999999999.99");

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private AccountType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(name = "balance_updated_at", nullable = false)
    private Instant balanceUpdatedAt;

    @Column(name = "closing_day")
    private Short closingDay;

    @Column(name = "due_day")
    private Short dueDay;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Versão da linha (S7-12, D-08). O Hibernate incrementa a cada alteração da conta. A confirmação absoluta do
     * saldo compara a versão observada pelo cliente com esta, sob lock, e devolve conflito se mudou.
     */
    @Version
    @Column(nullable = false)
    private long version;

    protected Account() {
    }

    public Account(UUID userId, String name, AccountType type, BigDecimal balance, Short closingDay, Short dueDay) {
        this.userId = userId;
        this.name = name;
        this.type = type;
        this.balance = balance;
        this.balanceUpdatedAt = Instant.now();
        this.closingDay = closingDay;
        this.dueDay = dueDay;
    }

    public long getVersion() {
        return version;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void updateBalance(BigDecimal balance) {
        this.balance = balance;
        this.balanceUpdatedAt = Instant.now();
    }

    /**
     * Soma um lançamento manual ao saldo sem mexer em {@code balanceUpdatedAt}: essa data marca a última
     * <b>confirmação</b> do saldo (valor informado, OFX, aporte) e é a referência para decidir se um lançamento
     * já está contido no saldo e se um OFX pode sobrescrevê-lo. Use com a conta travada
     * ({@code AccountService.lockOwned} / {@code AccountRepository.findAllOwnedForUpdate}).
     */
    public void applyDelta(BigDecimal delta) {
        BigDecimal next = this.balance.add(delta);
        if (next.abs().compareTo(BALANCE_LIMIT) > 0) {
            throw new BusinessRuleException("O saldo da conta ficaria fora do limite permitido.");
        }
        this.balance = next;
    }

    public void updateCardCycle(Short closingDay, Short dueDay) {
        this.closingDay = closingDay;
        this.dueDay = dueDay;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public AccountType getType() {
        return type;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Instant getBalanceUpdatedAt() {
        return balanceUpdatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Short getClosingDay() {
        return closingDay;
    }

    public Short getDueDay() {
        return dueDay;
    }
}
