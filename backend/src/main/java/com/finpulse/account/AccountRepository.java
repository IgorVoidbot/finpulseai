package com.finpulse.account;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Todo acesso é escopado por usuário (PRD §6.2.5). */
public interface AccountRepository extends JpaRepository<Account, UUID> {

    List<Account> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    Optional<Account> findByIdAndUserId(UUID id, UUID userId);

    /** SELECT ... FOR UPDATE: serializa ajustes concorrentes de saldo da mesma conta. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id and a.userId = :userId")
    Optional<Account> findOwnedForUpdate(@Param("id") UUID id, @Param("userId") UUID userId);

    /** Todas as contas do usuário com FOR UPDATE, sempre na mesma ordem (por id) para não haver deadlock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.userId = :userId order by a.id")
    List<Account> findAllOwnedForUpdate(@Param("userId") UUID userId);
}
