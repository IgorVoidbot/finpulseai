package com.finpulse.user;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record ProfileResponse(
            BigDecimal netSalary,
            Integer payday,
            BigDecimal estimateGroceriesMonthly,
            BigDecimal estimateMealsMonthly,
            BigDecimal estimateTransportMonthly,
            BigDecimal estimateHealthMonthly,
            int reserveMonths,
            BigDecimal safetyFloor,
            BigDecimal safetyPercent,
            BigDecimal minContribution,
            BigDecimal targetFixedIncome,
            BigDecimal targetEquity,
            BigDecimal targetReits,
            boolean onboardingComplete) {
    }

    /** Atualização completa do perfil (PUT). Valores monetários com no máximo 2 casas decimais. */
    public record UpdateProfileRequest(
            @NotNull(message = "informe o salário líquido") @DecimalMin("0.00") @Digits(integer = 17, fraction = 2)
            BigDecimal netSalary,
            @NotNull(message = "informe o dia do pagamento") @Min(1) @Max(31) Integer payday,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal estimateGroceriesMonthly,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal estimateMealsMonthly,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal estimateTransportMonthly,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal estimateHealthMonthly,
            @Min(3) @Max(12) Integer reserveMonths,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal safetyFloor,
            @DecimalMin("0.00") @DecimalMax("1.00") @Digits(integer = 1, fraction = 8) BigDecimal safetyPercent,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal minContribution,
            // Alocação-alvo: informe as três (frações que somam 1) ou nenhuma.
            @DecimalMin("0.00") @DecimalMax("1.00") @Digits(integer = 1, fraction = 8) BigDecimal targetFixedIncome,
            @DecimalMin("0.00") @DecimalMax("1.00") @Digits(integer = 1, fraction = 8) BigDecimal targetEquity,
            @DecimalMin("0.00") @DecimalMax("1.00") @Digits(integer = 1, fraction = 8) BigDecimal targetReits) {
    }
}
