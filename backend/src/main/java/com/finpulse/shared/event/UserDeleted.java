package com.finpulse.shared.event;

import java.util.Objects;
import java.util.UUID;

/**
 * Publicado na transação que apaga o usuário (DELETE /me, LGPD). Os ouvintes rodam após o commit e descartam
 * tudo o que está em memória ligado ao {@code userId} (caches, gerações, cota, usuários ativos).
 */
public record UserDeleted(UUID userId) {
    public UserDeleted {
        Objects.requireNonNull(userId);
    }
}
