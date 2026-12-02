package com.finpulse.market;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** Último valor conhecido de um indicador ou cotação — fallback quando a fonte externa falha. */
@Entity
@Table(name = "market_snapshots")
@IdClass(MarketSnapshot.Key.class)
public class MarketSnapshot {

    public enum Kind { INDICATOR, QUOTE }

    public static class Key implements Serializable {
        private Kind kind;
        private String code;

        public Key() {
        }

        public Key(Kind kind, String code) {
            this.kind = kind;
            this.code = code;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && kind == k.kind && Objects.equals(code, k.code);
        }

        @Override
        public int hashCode() {
            return Objects.hash(kind, code);
        }
    }

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private Kind kind;

    @Id
    @Column(length = 20)
    private String code;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal value;

    @Column(name = "reference_date", nullable = false)
    private LocalDate referenceDate;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected MarketSnapshot() {
    }

    public MarketSnapshot(Kind kind, String code, BigDecimal value, LocalDate referenceDate, Instant fetchedAt) {
        this.kind = kind;
        this.code = code;
        update(value, referenceDate, fetchedAt);
    }

    public final void update(BigDecimal value, LocalDate referenceDate, Instant fetchedAt) {
        this.value = value;
        this.referenceDate = referenceDate;
        this.fetchedAt = fetchedAt;
    }

    public String getCode() {
        return code;
    }

    public BigDecimal getValue() {
        return value;
    }

    public LocalDate getReferenceDate() {
        return referenceDate;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }
}
