package com.finpulse.portfolio;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContributionRepository extends JpaRepository<Contribution, UUID> {
}
