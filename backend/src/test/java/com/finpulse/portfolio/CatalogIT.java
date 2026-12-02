package com.finpulse.portfolio;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.AbstractIntegrationTest;
import com.finpulse.market.MarketSnapshot;
import com.finpulse.market.MarketSnapshotRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** V2: o contexto sobe com ddl-auto=validate (entidades ↔ schema) e o catálogo vem pré-populado. */
class CatalogIT extends AbstractIntegrationTest {

    @Autowired
    AssetRepository assets;

    @Autowired
    MarketSnapshotRepository snapshots;

    @Test
    void catalogIsSeededWithCuratedAssets() {
        List<Asset> all = assets.findAllByActiveTrueOrderByAssetClassAscPriorityAsc();
        Map<AssetClass, Long> byClass = all.stream().collect(Collectors.groupingBy(Asset::getAssetClass,
                Collectors.counting()));

        assertThat(byClass).containsEntry(AssetClass.RESERVE_LIQUID, 2L).containsEntry(AssetClass.FIXED_INCOME, 1L)
                .containsEntry(AssetClass.EQUITY, 10L).containsEntry(AssetClass.REIT, 5L);
        assertThat(all).filteredOn(a -> a.getAssetClass().isVariableIncome())
                .allSatisfy(a -> assertThat(a.getKind().isQuoted()).isTrue())
                .allSatisfy(a -> assertThat(a.getTicker()).doesNotEndWith("F"));
        // Ao menos 4 setores distintos em renda variável: o teto de 25% por setor é atingível.
        assertThat(all.stream().filter(a -> a.getAssetClass().isVariableIncome()).map(Asset::getSector).distinct())
                .hasSizeGreaterThanOrEqualTo(4);
        // Dentro de cada classe, a ordem é a prioridade curada.
        assertThat(all).filteredOn(a -> a.getAssetClass() == AssetClass.RESERVE_LIQUID)
                .extracting(Asset::getTicker).containsExactly("TESOURO-SELIC", "CDB-DI-LIQ");
    }

    @Test
    void snapshotsUpsertByKindAndCode() {
        snapshots.save(new MarketSnapshot(MarketSnapshot.Kind.QUOTE, "TEST11", new BigDecimal("10.50"),
                LocalDate.of(2026, 3, 10), Instant.parse("2026-03-10T15:00:00Z")));
        var loaded = snapshots.findById(new MarketSnapshot.Key(MarketSnapshot.Kind.QUOTE, "TEST11")).orElseThrow();
        loaded.update(new BigDecimal("11.00"), LocalDate.of(2026, 3, 11), Instant.parse("2026-03-11T15:00:00Z"));
        snapshots.save(loaded);

        assertThat(snapshots.findAllByKindAndCodeIn(MarketSnapshot.Kind.QUOTE, List.of("TEST11")))
                .singleElement().satisfies(s -> assertThat(s.getValue()).isEqualByComparingTo("11.00"));
        snapshots.deleteById(new MarketSnapshot.Key(MarketSnapshot.Kind.QUOTE, "TEST11"));
    }
}
