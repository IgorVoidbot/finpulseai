package com.finpulse.explain;

import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Ponto único da camada de explicação. Hoje devolve sempre o template determinístico. A reescrita opcional por LLM
 * (S5-02) entra aqui, com o template como fallback silencioso.
 *
 * <p>O {@code userId} serve só para controles locais (cota diária). Ele nunca vai para o explainer nem para
 * serviços externos.
 */
@Service
public class ExplanationService {

    private final TemplateExplainer templates = new TemplateExplainer();

    public Explanation explain(UUID userId, ExplainablePlan plan) {
        return templates.explain(plan);
    }
}
