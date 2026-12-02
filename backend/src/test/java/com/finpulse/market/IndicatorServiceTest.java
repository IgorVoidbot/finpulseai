package com.finpulse.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finpulse.market.BcbSgsClient.Point;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IndicatorServiceTest {

    private final BcbSgsClient client = mock(BcbSgsClient.class);
    private final MarketSnapshotRepository repo = mock(MarketSnapshotRepository.class);
    private final Map<MarketSnapshot.Key, MarketSnapshot> store = new HashMap<>();
    private final Clock clock = Clock.fixed(Instant.parse("2026-03-10T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private IndicatorService service;

    @BeforeEach
    void setUp() {
        when(repo.findById(any())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<MarketSnapshot.Key>getArgument(0))));
        when(repo.save(any())).thenAnswer(inv -> {
            MarketSnapshot s = inv.getArgument(0);
            store.put(new MarketSnapshot.Key(MarketSnapshot.Kind.INDICATOR, s.getCode()), s);
            return s;
        });
        var props = new MarketProperties(
                new MarketProperties.Bcb("http://x", Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofHours(24)),
                null);
        service = new IndicatorService(client, repo, props, clock);
    }

    private void stubHealthySource() {
        when(client.fetch(eq(BcbSgsClient.SELIC_TARGET), any(), any()))
                .thenReturn(List.of(new Point(LocalDate.of(2026, 3, 10), new BigDecimal("15.00"))));
        when(client.fetch(eq(BcbSgsClient.CDI_DAILY), any(), any()))
                .thenReturn(List.of(new Point(LocalDate.of(2026, 3, 9), new BigDecimal("0.055131"))));
        List<Point> ipca = new ArrayList<>();
        // 13 meses: só os 12 últimos entram (o primeiro, 1,00%, deve ser ignorado).
        ipca.add(new Point(LocalDate.of(2025, 1, 1), new BigDecimal("1.00")));
        String[] m = {"0.16", "0.13", "0.56", "0.43", "0.26", "0.24", "0.26", "-0.11", "0.48", "0.09", "0.18", "0.33"};
        for (int i = 0; i < 12; i++) {
            ipca.add(new Point(LocalDate.of(2025, 2, 1).plusMonths(i), new BigDecimal(m[i])));
        }
        when(client.fetch(eq(BcbSgsClient.IPCA_MONTHLY), any(), any())).thenReturn(ipca);
    }

    @Test
    void convertsUnitsPersistsSnapshotsAndCaches() {
        stubHealthySource();
        var ind = service.current();

        assertThat(ind.selic().value()).isEqualByComparingTo("0.15000000");
        assertThat(ind.cdi().value()).isEqualByComparingTo("0.14899981");
        assertThat(ind.ipca12m().value()).isEqualByComparingTo("0.03049974");
        assertThat(ind.ipca12m().referenceDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(ind.anyStale()).isFalse();
        assertThat(store).hasSize(3);

        service.current(); // cache de 24h
        verify(client, times(1)).fetch(eq(BcbSgsClient.SELIC_TARGET), any(), any());
    }

    @Test
    void sendsExplicitDateWindows() {
        stubHealthySource();
        service.current();
        verify(client).fetch(BcbSgsClient.SELIC_TARGET, LocalDate.of(2026, 2, 23), LocalDate.of(2026, 3, 10));
        verify(client).fetch(BcbSgsClient.IPCA_MONTHLY, LocalDate.of(2024, 12, 1), LocalDate.of(2026, 3, 10));
    }

    @Test
    void fallsBackToSnapshotMarkedStaleAndDoesNotCacheFallback() {
        stubHealthySource();
        service.current();                          // popula snapshots
        service = new IndicatorService(client, repo, new MarketProperties(
                new MarketProperties.Bcb("http://x", Duration.ofSeconds(1), Duration.ofSeconds(1),
                        Duration.ofHours(24)), null), clock); // cache vazio
        when(client.fetch(eq(BcbSgsClient.CDI_DAILY), any(), any()))
                .thenThrow(new MarketDataUnavailableException("fora do ar"));

        var ind = service.current();
        assertThat(ind.cdi().stale()).isTrue();
        assertThat(ind.cdi().value()).isEqualByComparingTo("0.14899981");
        assertThat(ind.selic().stale()).isFalse();

        service.current(); // com fallback não cacheia: tenta a fonte de novo
        verify(client, times(3)).fetch(eq(BcbSgsClient.CDI_DAILY), any(), any());
    }

    @Test
    void unavailableWithoutSnapshotNeverInventsARate() {
        when(client.fetch(anyInt(), any(), any())).thenThrow(new MarketDataUnavailableException("fora do ar"));
        assertThatThrownBy(service::current).isInstanceOf(MarketDataUnavailableException.class)
                .hasMessageContaining("sem valor anterior");
    }

    @Test
    void ipcaWithFewerThanTwelveMonthsUsesFallback() {
        stubHealthySource();
        when(client.fetch(eq(BcbSgsClient.IPCA_MONTHLY), any(), any()))
                .thenReturn(List.of(new Point(LocalDate.of(2026, 1, 1), new BigDecimal("0.33"))));
        assertThatThrownBy(service::current).isInstanceOf(MarketDataUnavailableException.class);
    }
}
