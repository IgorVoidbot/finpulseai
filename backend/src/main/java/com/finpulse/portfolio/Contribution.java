package com.finpulse.portfolio;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** Aporte confirmado pelo usuário, com seus itens. */
@Entity
@Table(name = "contributions")
public class Contribution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "contribution_date", nullable = false)
    private LocalDate contributionDate;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "from_account_id")
    private UUID fromAccountId;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "contribution_id", nullable = false)
    private List<ContributionItem> items = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Contribution() {
    }

    public Contribution(UUID userId, LocalDate contributionDate, UUID fromAccountId, List<ContributionItem> items) {
        this.userId = userId;
        this.contributionDate = contributionDate;
        this.fromAccountId = fromAccountId;
        this.items.addAll(items);
        this.totalAmount = items.stream().map(ContributionItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public UUID getId() {
        return id;
    }

    public LocalDate getContributionDate() {
        return contributionDate;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public List<ContributionItem> getItems() {
        return List.copyOf(items);
    }
}
