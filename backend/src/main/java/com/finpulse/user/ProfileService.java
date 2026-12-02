package com.finpulse.user;

import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.money.Money;
import com.finpulse.user.ProfileDtos.ProfileResponse;
import com.finpulse.user.ProfileDtos.UpdateProfileRequest;
import com.finpulse.shared.error.BusinessRuleException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import com.finpulse.shared.event.FinancialDataChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final FinancialProfileRepository profiles;
    private final ApplicationEventPublisher events;

    public ProfileService(FinancialProfileRepository profiles, ApplicationEventPublisher events) {
        this.profiles = profiles;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public ProfileResponse get(UUID userId) {
        return toResponse(load(userId));
    }

    @Transactional
    public ProfileResponse update(UUID userId, UpdateProfileRequest req) {
        FinancialProfile p = load(userId);
        p.setNetSalary(Money.normalize(req.netSalary()));
        p.setPayday(req.payday().shortValue());
        p.setEstimateGroceriesMonthly(Money.normalizeNullable(req.estimateGroceriesMonthly()));
        p.setEstimateMealsMonthly(Money.normalizeNullable(req.estimateMealsMonthly()));
        p.setEstimateTransportMonthly(Money.normalizeNullable(req.estimateTransportMonthly()));
        p.setEstimateHealthMonthly(Money.normalizeNullable(req.estimateHealthMonthly()));
        if (req.reserveMonths() != null) {
            p.setReserveMonths(req.reserveMonths().shortValue());
        }
        if (req.safetyFloor() != null) {
            p.setSafetyFloor(Money.normalize(req.safetyFloor()));
        }
        if (req.safetyPercent() != null) {
            p.setSafetyPercent(req.safetyPercent().setScale(8, RoundingMode.HALF_EVEN));
        }
        if (req.minContribution() != null) {
            p.setMinContribution(Money.normalize(req.minContribution()));
        }
        applyTargetAllocation(p, req);
        events.publishEvent(new FinancialDataChanged(userId));
        return toResponse(p);
    }

    private static void applyTargetAllocation(FinancialProfile p, UpdateProfileRequest req) {
        List<BigDecimal> targets = Arrays.asList(req.targetFixedIncome(), req.targetEquity(), req.targetReits());
        long informed = targets.stream().filter(Objects::nonNull).count();
        if (informed == 0) {
            return;
        }
        if (informed != 3) {
            throw new BusinessRuleException("Informe as três frações da alocação-alvo (renda fixa, ações e FIIs).");
        }
        BigDecimal sum = targets.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(BigDecimal.ONE) != 0) {
            throw new BusinessRuleException("A alocação-alvo precisa somar 100% (soma informada: "
                    + sum.movePointRight(2).stripTrailingZeros().toPlainString() + "%).");
        }
        p.setTargetAllocation(req.targetFixedIncome().setScale(8, RoundingMode.HALF_EVEN),
                req.targetEquity().setScale(8, RoundingMode.HALF_EVEN),
                req.targetReits().setScale(8, RoundingMode.HALF_EVEN));
    }

    private FinancialProfile load(UUID userId) {
        return profiles.findById(userId).orElseThrow(() -> new NotFoundException("Perfil não encontrado."));
    }

    private static ProfileResponse toResponse(FinancialProfile p) {
        return new ProfileResponse(
                p.getNetSalary(),
                p.getPayday() == null ? null : p.getPayday().intValue(),
                p.getEstimateGroceriesMonthly(),
                p.getEstimateMealsMonthly(),
                p.getEstimateTransportMonthly(),
                p.getEstimateHealthMonthly(),
                p.getReserveMonths(),
                p.getSafetyFloor(),
                p.getSafetyPercent(),
                p.getMinContribution(),
                p.getTargetFixedIncome(),
                p.getTargetEquity(),
                p.getTargetReits(),
                p.isOnboardingComplete());
    }
}
