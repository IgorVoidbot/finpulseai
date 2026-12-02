package com.finpulse.plan;

import com.finpulse.config.CurrentUserId;
import com.finpulse.engine.projection.ProjectionModel.ProjectionResult;
import com.finpulse.plan.PlanDtos.PlanResponse;
import com.finpulse.shared.error.BusinessRuleException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/plan")
public class PlanController {

    private static final BigDecimal MAX_MONTHLY = new BigDecimal("1000000.00");

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    /**
     * Plano de hoje: Saldo Livre + plano de aporte + simulação + dados de mercado + aviso educacional.
     *
     * @param monthlyContribution aporte mensal para o simulador (slider); padrão = Saldo Livre de hoje
     */
    @GetMapping("/today")
    public PlanResponse today(@CurrentUserId UUID userId,
            @RequestParam(required = false) BigDecimal monthlyContribution) {
        if (monthlyContribution != null) {
            validateMonthly(monthlyContribution);
        }
        return planService.today(userId, monthlyContribution);
    }

    /**
     * Recalcula só a simulação para um aporte mensal customizado (slider). Leve: usa indicadores em cache e não
     * consulta cotações nem recalcula o Saldo Livre.
     */
    @GetMapping("/simulation")
    public ProjectionResult simulation(@CurrentUserId UUID userId, @RequestParam BigDecimal monthlyContribution) {
        validateMonthly(monthlyContribution);
        return planService.simulate(monthlyContribution);
    }

    private static void validateMonthly(BigDecimal monthlyContribution) {
        if (monthlyContribution.signum() < 0 || monthlyContribution.compareTo(MAX_MONTHLY) > 0
                || monthlyContribution.stripTrailingZeros().scale() > 2) {
            throw new BusinessRuleException("Aporte mensal deve estar entre R$ 0,00 e R$ 1.000.000,00, com até 2 casas.");
        }
    }
}
