package com.finpulse.portfolio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Todo acesso é escopado por usuário (PRD §6.2.5). */
public interface PortfolioPositionRepository extends JpaRepository<PortfolioPosition, UUID> {

    List<PortfolioPosition> findAllByUserId(UUID userId);

    Optional<PortfolioPosition> findByUserIdAndTicker(UUID userId, String ticker);
}
