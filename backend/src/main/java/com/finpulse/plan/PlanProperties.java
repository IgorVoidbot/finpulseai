package com.finpulse.plan;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parâmetros do plano diário. Premissas do simulador são configuráveis e sempre exibidas ao usuário.
 *
 * @param sectorCap              teto setorial da renda variável (PRD §4.2 R3)
 * @param maxAssetsPerContribution limite de ativos por aporte (R5)
 * @param inflationExpectation   IPCA anual esperado para deflacionar a simulação (PRD §4.3, padrão 4%)
 * @param equityRealRates        cenários reais anuais de renda variável: pessimista, base, otimista
 * @param horizonsMonths         horizontes da simulação
 */
@ConfigurationProperties(prefix = "finpulse.plan")
public record PlanProperties(BigDecimal sectorCap, int maxAssetsPerContribution, BigDecimal inflationExpectation,
        List<BigDecimal> equityRealRates, List<Integer> horizonsMonths) {

    public PlanProperties {
        if (equityRealRates == null || equityRealRates.size() != 3) {
            throw new IllegalArgumentException("finpulse.plan.equity-real-rates precisa de 3 valores");
        }
    }
}
