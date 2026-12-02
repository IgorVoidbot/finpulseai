package com.finpulse.transaction;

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
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** Transação normalizada. {@code amount} é assinado: negativo = saída, positivo = entrada. */
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "import_batch_id", updatable = false)
    private UUID importBatchId;

    @Column(name = "occurred_on", nullable = false)
    private LocalDate occurredOn;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "normalized_description", nullable = false, length = 500)
    private String normalizedDescription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransactionCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "category_source", nullable = false, length = 20)
    private CategorySource categorySource;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private TransactionSource source;

    @Column(name = "external_id", length = 255, updatable = false)
    private String externalId;

    @Column(name = "dedup_key", nullable = false, length = 300, updatable = false)
    private String dedupKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    public Transaction(UUID userId, UUID accountId, UUID importBatchId, LocalDate occurredOn, BigDecimal amount,
            String description, String normalizedDescription, TransactionCategory category,
            CategorySource categorySource, TransactionSource source, String externalId, String dedupKey) {
        this.userId = userId;
        this.accountId = accountId;
        this.importBatchId = importBatchId;
        this.occurredOn = occurredOn;
        this.amount = amount;
        this.description = description;
        this.normalizedDescription = normalizedDescription;
        this.category = category;
        this.categorySource = categorySource;
        this.source = source;
        this.externalId = externalId;
        this.dedupKey = dedupKey;
    }

    public void changeCategory(TransactionCategory category, CategorySource source) {
        this.category = category;
        this.categorySource = source;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getImportBatchId() {
        return importBatchId;
    }

    public LocalDate getOccurredOn() {
        return occurredOn;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getDescription() {
        return description;
    }

    public String getNormalizedDescription() {
        return normalizedDescription;
    }

    public TransactionCategory getCategory() {
        return category;
    }

    public CategorySource getCategorySource() {
        return categorySource;
    }

    public TransactionSource getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getDedupKey() {
        return dedupKey;
    }
}
