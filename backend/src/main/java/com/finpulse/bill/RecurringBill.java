package com.finpulse.bill;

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
@Table(name = "recurring_bills")
public class RecurringBill {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "due_day", nullable = false)
    private short dueDay;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "match_keyword", length = 100)
    private String matchKeyword;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RecurringBill() {
    }

    public RecurringBill(UUID userId) {
        this.userId = userId;
    }

    public void update(String name, BigDecimal amount, short dueDay, PaymentMethod paymentMethod,
            String matchKeyword, boolean active) {
        this.name = name;
        this.amount = amount;
        this.dueDay = dueDay;
        this.paymentMethod = paymentMethod;
        this.matchKeyword = matchKeyword;
        this.active = active;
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

    public BigDecimal getAmount() {
        return amount;
    }

    public short getDueDay() {
        return dueDay;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getMatchKeyword() {
        return matchKeyword;
    }

    public boolean isActive() {
        return active;
    }
}
