package com.finpulse.shared.event;

import java.util.Objects;
import java.util.UUID;

/**
 * Publicado sempre que um dado que afeta o Saldo Livre muda (transação, conta, conta fixa, perfil, regra).
 * Consumido após o commit para invalidar caches do usuário.
 */
public record FinancialDataChanged(UUID userId) {
    public FinancialDataChanged {
        Objects.requireNonNull(userId);
    }
}
