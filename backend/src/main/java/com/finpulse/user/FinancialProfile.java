package com.finpulse.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UpdateTimestamp;

/** Perfil financeiro (1:1 com o usuário). Criado com padrões no cadastro e completado no onboarding. */
@Entity
@Table(name = "financial_profiles")
public class FinancialProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "net_salary", precision = 19, scale = 2)
    private BigDecimal netSalary;

    @Column(name = "payday")
    private Short payday;

    @Column(name = "estimate_groceries_monthly", precision = 19, scale = 2)
    private BigDecimal estimateGroceriesMonthly;

    @Column(name = "estimate_meals_monthly", precision = 19, scale = 2)
    private BigDecimal estimateMealsMonthly;

    @Column(name = "estimate_transport_monthly", precision = 19, scale = 2)
    private BigDecimal estimateTransportMonthly;

    @Column(name = "estimate_health_monthly", precision = 19, scale = 2)
    private BigDecimal estimateHealthMonthly;

    @Column(name = "reserve_months", nullable = false)
    private short reserveMonths = 3;

    @Column(name = "safety_floor", nullable = false, precision = 19, scale = 2)
    private BigDecimal safetyFloor = new BigDecimal("50.00");

    @Column(name = "safety_percent", nullable = false, precision = 12, scale = 8)
    private BigDecimal safetyPercent = new BigDecimal("0.10000000");

    @Column(name = "min_contribution", nullable = false, precision = 19, scale = 2)
    private BigDecimal minContribution = new BigDecimal("10.00");

    /** Alocação-alvo por classe (frações que somam 1) — PRD §4.2 R2. */
    @Column(name = "target_fixed_income", nullable = false, precision = 12, scale = 8)
    private BigDecimal targetFixedIncome = new BigDecimal("0.60000000");

    @Column(name = "target_equity", nullable = false, precision = 12, scale = 8)
    private BigDecimal targetEquity = new BigDecimal("0.25000000");

    @Column(name = "target_reits", nullable = false, precision = 12, scale = 8)
    private BigDecimal targetReits = new BigDecimal("0.15000000");

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FinancialProfile() {
    }

    public FinancialProfile(UUID userId) {
        this.userId = userId;
    }

    /** Onboarding completo quando há dados mínimos para o motor de Saldo Livre. */
    public boolean isOnboardingComplete() {
        return netSalary != null && payday != null;
    }

    public UUID getUserId() {
        return userId;
    }

    public BigDecimal getNetSalary() {
        return netSalary;
    }

    public void setNetSalary(BigDecimal netSalary) {
        this.netSalary = netSalary;
    }

    public Short getPayday() {
        return payday;
    }

    public void setPayday(Short payday) {
        this.payday = payday;
    }

    public BigDecimal getEstimateGroceriesMonthly() {
        return estimateGroceriesMonthly;
    }

    public void setEstimateGroceriesMonthly(BigDecimal v) {
        this.estimateGroceriesMonthly = v;
    }

    public BigDecimal getEstimateMealsMonthly() {
        return estimateMealsMonthly;
    }

    public void setEstimateMealsMonthly(BigDecimal v) {
        this.estimateMealsMonthly = v;
    }

    public BigDecimal getEstimateTransportMonthly() {
        return estimateTransportMonthly;
    }

    public void setEstimateTransportMonthly(BigDecimal v) {
        this.estimateTransportMonthly = v;
    }

    public BigDecimal getEstimateHealthMonthly() {
        return estimateHealthMonthly;
    }

    public void setEstimateHealthMonthly(BigDecimal v) {
        this.estimateHealthMonthly = v;
    }

    public short getReserveMonths() {
        return reserveMonths;
    }

    public void setReserveMonths(short reserveMonths) {
        this.reserveMonths = reserveMonths;
    }

    public BigDecimal getSafetyFloor() {
        return safetyFloor;
    }

    public void setSafetyFloor(BigDecimal safetyFloor) {
        this.safetyFloor = safetyFloor;
    }

    public BigDecimal getSafetyPercent() {
        return safetyPercent;
    }

    public void setSafetyPercent(BigDecimal safetyPercent) {
        this.safetyPercent = safetyPercent;
    }

    public BigDecimal getMinContribution() {
        return minContribution;
    }

    public void setMinContribution(BigDecimal minContribution) {
        this.minContribution = minContribution;
    }

    public BigDecimal getTargetFixedIncome() {
        return targetFixedIncome;
    }

    public BigDecimal getTargetEquity() {
        return targetEquity;
    }

    public BigDecimal getTargetReits() {
        return targetReits;
    }

    public void setTargetAllocation(BigDecimal fixedIncome, BigDecimal equity, BigDecimal reits) {
        this.targetFixedIncome = fixedIncome;
        this.targetEquity = equity;
        this.targetReits = reits;
    }
}
