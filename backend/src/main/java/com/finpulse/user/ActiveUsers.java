package com.finpulse.user;

import com.finpulse.shared.event.UserDeleted;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Diz se o {@code sub} de um JWT ainda corresponde a um usuário existente. É o que revoga, na hora, os tokens de
 * um usuário que apagou a conta: o JWT é stateless e continuaria válido até o {@code exp}.
 *
 * <p>O resultado fica em cache (evita uma consulta por requisição). A entrada é descartada após o commit da
 * exclusão; como o {@code get} do Caffeine é atômico com o {@code invalidate}, uma consulta em andamento não
 * consegue regravar "existe" depois disso. Cache em memória: vale para uma instância (PRD §6.1).
 */
@Component
public class ActiveUsers {

    private final UserRepository users;
    private final Cache<UUID, Boolean> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(10))
            .maximumSize(100_000)
            .build();

    public ActiveUsers(UserRepository users) {
        this.users = users;
    }

    public boolean exists(UUID userId) {
        return cache.get(userId, users::existsById);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onUserDeleted(UserDeleted event) {
        cache.invalidate(event.userId());
    }
}
