package com.finpulse.portfolio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UpdateTimestamp;

/** Posição do usuário em um ativo. Renda fixa: {@code quantity} nula e valor = custo (sem marcação a mercado). */
@Entity
@Table(name = "portfolio_positions")
public class PortfolioPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 20, updatable = false)
    private String ticker;

    @Column(precision = 19, scale = 8)
    private BigDecimal quantity;

    @Column(name = "total_cost", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalCost;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PortfolioPosition() {
    }

    public PortfolioPosition(UUID userId, String ticker, boolean quoted) {
        this.userId = userId;
        this.ticker = ticker;
        this.quantity = quoted ? BigDecimal.ZERO.setScale(8) : null;
        this.totalCost = BigDecimal.ZERO.setScale(2);
    }

    /** Soma um aporte à posição. {@code quantity} só para ativos cotados. */
    public void add(BigDecimal amount, BigDecimal addedQuantity) {
        this.totalCost = this.totalCost.add(amount);
        if (addedQuantity != null) {
            this.quantity = (this.quantity == null ? BigDecimal.ZERO : this.quantity).add(addedQuantity);
        }
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTicker() {
        return ticker;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getTotalCost() {
        return totalCost;
    }
}
