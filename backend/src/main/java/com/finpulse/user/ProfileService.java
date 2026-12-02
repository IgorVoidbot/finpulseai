package com.finpulse.user;

import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.money.Money;
import com.finpulse.user.ProfileDtos.ProfileResponse;
import com.finpulse.user.ProfileDtos.UpdateProfileRequest;
import java.math.RoundingMode;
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
        events.publishEvent(new FinancialDataChanged(userId));
        return toResponse(p);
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
                p.isOnboardingComplete());
    }
}
