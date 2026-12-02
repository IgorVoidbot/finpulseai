package com.finpulse.categorization;

import com.finpulse.transaction.TransactionCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** Regra aprendida a partir de uma correção do usuário. {@code keyword} está normalizada. */
@Entity
@Table(name = "categorization_rules")
public class CategorizationRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 100, updatable = false)
    private String keyword;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransactionCategory category;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CategorizationRule() {
    }

    public CategorizationRule(UUID userId, String keyword, TransactionCategory category) {
        this.userId = userId;
        this.keyword = keyword;
        this.category = category;
    }

    public void changeCategory(TransactionCategory category) {
        this.category = category;
    }

    public String getKeyword() {
        return keyword;
    }

    public TransactionCategory getCategory() {
        return category;
    }

    public Categorizer.Rule toRule() {
        return new Categorizer.Rule(keyword, category);
    }
}
