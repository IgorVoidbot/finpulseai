package com.finpulse.transaction;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Todo acesso é escopado por usuário (PRD §6.2.5). Listagens usam especificações com filtro de userId. */
public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);

    List<Transaction> findAllByUserIdAndOccurredOnBetween(UUID userId, LocalDate from, LocalDate to);

    @Query("""
            select t from Transaction t
             where t.userId = :userId and t.occurredOn <= :today
               and (t.occurredOn >= :recentFrom or t.accountId in :cardIds or t.category = :paymentCategory)
            """)
    List<Transaction> findCashflowWithInvoiceHistory(@Param("userId") UUID userId,
            @Param("recentFrom") LocalDate recentFrom, @Param("today") LocalDate today,
            @Param("cardIds") Collection<UUID> cardIds, @Param("paymentCategory") TransactionCategory paymentCategory);

    @Query("select min(t.occurredOn) from Transaction t where t.userId = :userId")
    Optional<LocalDate> findEarliestOccurredOn(@Param("userId") UUID userId);

    @Query("select t.dedupKey from Transaction t where t.accountId = :accountId and t.dedupKey in :keys")
    Set<String> findExistingDedupKeys(@Param("accountId") UUID accountId, @Param("keys") Collection<String> keys);

    /**
     * Reaplica uma regra do usuário às transações existentes que casam com a palavra-chave (palavra inteira),
     * preservando categorias definidas manualmente.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Transaction t
               set t.category = :category, t.categorySource = com.finpulse.transaction.CategorySource.USER_RULE
             where t.userId = :userId
               and t.categorySource <> com.finpulse.transaction.CategorySource.MANUAL
               and concat(' ', t.normalizedDescription, ' ') like :pattern
            """)
    int applyUserRule(@Param("userId") UUID userId, @Param("pattern") String pattern,
            @Param("category") TransactionCategory category);
}
