package com.finpulse.user;

import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.event.UserDeleted;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exclusão total dos dados do usuário (LGPD, art. 18; PRD §7).
 *
 * <p>Um único {@code DELETE} em {@code users}: todas as tabelas do usuário têm FK com {@code ON DELETE CASCADE}
 * (perfil, contas, transações, lotes de importação, contas fixas, regras, posições, aportes e, por eles, os
 * itens de aporte). Tabelas globais ({@code asset_catalog}, {@code market_snapshots}) não têm FK para
 * {@code users} e ficam intactas. {@code UserDeletionIT} verifica as duas coisas pelo catálogo do PostgreSQL,
 * então uma tabela nova sem cascata quebra o teste.
 *
 * <p>Depois do commit, {@link UserDeleted} limpa os caches em memória e revoga os JWTs ainda não expirados.
 */
@Service
public class UserDeletionService {

    private static final Logger log = LoggerFactory.getLogger(UserDeletionService.class);

    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public UserDeletionService(UserRepository users, ApplicationEventPublisher events) {
        this.users = users;
        this.events = events;
    }

    @Transactional
    public void deleteEverything(UUID userId) {
        if (users.deleteByIdReturningCount(userId) == 0) {
            throw new NotFoundException("Usuário não encontrado.");
        }
        events.publishEvent(new UserDeleted(userId));
        // Só o ID (pseudônimo, sem dado pessoal): registra que a exclusão foi atendida.
        log.info("user deleted id={}", userId);
    }
}
