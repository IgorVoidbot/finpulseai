package com.finpulse.market;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketSnapshotRepository extends JpaRepository<MarketSnapshot, MarketSnapshot.Key> {

    List<MarketSnapshot> findAllByKindAndCodeIn(MarketSnapshot.Kind kind, Collection<String> codes);
}
