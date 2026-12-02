package com.finpulse.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QuoteServiceTest {

    private final BrapiClient client = mock(BrapiClient.class);
    private final MarketSnapshotRepository repo = mock(MarketSnapshotRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-03-10T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private QuoteService service;

    @BeforeEach
    void setUp() {
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var props = new MarketProperties(null, new MarketProperties.Brapi("http://x", null, 10, 3,
                Duration.ZERO, Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofMinutes(15)));
        service = new QuoteService(client, repo, props, clock);
    }

    @Test
    void normalizesPriceToCentsPersistsAndCaches() {
        when(repo.findAllByKindAndCodeIn(eq(MarketSnapshot.Kind.QUOTE), anyCollection())).thenReturn(List.of());
        when(client.fetch(anyCollection())).thenReturn(Map.of("PETR4",
                new BrapiClient.RawQuote("PETR4", new BigDecimal("38.125"), Instant.parse("2026-03-10T20:07:00Z"))));

        var q = service.quotes(List.of("PETR4F")).get("PETR4");
        assertThat(q.price().toPlainString()).isEqualTo("38.12"); // HALF_EVEN
        assertThat(q.asOf()).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(q.stale()).isFalse();
        verify(repo).save(any());

        service.quotes(List.of("PETR4"));
        verify(client, times(1)).fetch(anyCollection());
    }

    @Test
    void fallsBackToSnapshotAndOmitsUnknown() {
        when(client.fetch(anyCollection())).thenReturn(Map.of());
        when(repo.findAllByKindAndCodeIn(eq(MarketSnapshot.Kind.QUOTE), anyCollection())).thenReturn(List.of(
                new MarketSnapshot(MarketSnapshot.Kind.QUOTE, "VALE3", new BigDecimal("60.50000000"),
                        LocalDate.of(2026, 3, 9), Instant.parse("2026-03-09T21:00:00Z"))));

        var quotes = service.quotes(List.of("VALE3", "SEMDADO3"));
        assertThat(quotes).containsOnlyKeys("VALE3");
        assertThat(quotes.get("VALE3").stale()).isTrue();
        assertThat(quotes.get("VALE3").price().toPlainString()).isEqualTo("60.50");

        // Fallback não é cacheado: a próxima chamada tenta a fonte de novo.
        service.quotes(List.of("VALE3"));
        verify(client, times(2)).fetch(anyCollection());
    }
}
