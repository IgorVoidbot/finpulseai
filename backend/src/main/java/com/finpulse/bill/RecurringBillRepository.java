package com.finpulse.bill;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Todo acesso é escopado por usuário (PRD §6.2.5). */
public interface RecurringBillRepository extends JpaRepository<RecurringBill, UUID> {

    List<RecurringBill> findAllByUserIdOrderByDueDayAscNameAsc(UUID userId);

    List<RecurringBill> findAllByUserIdAndActiveTrue(UUID userId);

    Optional<RecurringBill> findByIdAndUserId(UUID id, UUID userId);
}
