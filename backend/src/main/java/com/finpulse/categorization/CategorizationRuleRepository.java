package com.finpulse.categorization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategorizationRuleRepository extends JpaRepository<CategorizationRule, UUID> {

    List<CategorizationRule> findAllByUserId(UUID userId);

    Optional<CategorizationRule> findByUserIdAndKeyword(UUID userId, String keyword);
}
