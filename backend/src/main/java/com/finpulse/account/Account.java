package com.finpulse.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "accounts")
public class Account {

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

    public void rename(String name) {
        this.name = name;
    }

    public void updateBalance(BigDecimal balance) {
        this.balance = balance;
        this.balanceUpdatedAt = Instant.now();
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

    public Short getClosingDay() {
        return closingDay;
    }

    public Short getDueDay() {
        return dueDay;
    }
}
