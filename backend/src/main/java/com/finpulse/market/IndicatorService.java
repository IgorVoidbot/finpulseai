package com.finpulse.market;

import com.finpulse.market.BcbSgsClient.Point;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicadores macro (Selic, CDI, IPCA 12m) em FRAÇÃO, com cache de 24h e fallback para o último valor
 * persistido em {@code market_snapshots} (marcado como {@code stale}).
 */
@Service
public class IndicatorService {

    private static final Logger log = LoggerFactory.getLogger(IndicatorService.class);

    public static final String SELIC = "SELIC_ANNUAL";
    public static final String CDI = "CDI_ANNUAL";
    public static final String IPCA_12M = "IPCA_12M";

    /** Valor do indicador. {@code stale = true} quando veio do snapshot porque a fonte falhou. */
    public record Indicator(String code, BigDecimal value, LocalDate referenceDate, boolean stale) {
    }

    public record Indicators(Indicator selic, Indicator cdi, Indicator ipca12m) {
        public boolean anyStale() {
            return selic.stale() || cdi.stale() || ipca12m.stale();
        }
    }

    private final BcbSgsClient client;
    private final MarketSnapshotRepository snapshots;
    private final Clock clock;
    private final Cache<String, Indicators> cache;

    public IndicatorService(BcbSgsClient client, MarketSnapshotRepository snapshots, MarketProperties props,
            Clock clock) {
        this.client = client;
        this.snapshots = snapshots;
        this.clock = clock;
        this.cache = Caffeine.newBuilder().expireAfterWrite(props.bcb().cacheTtl()).maximumSize(1).build();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Indicators current() {
        Indicators cached = cache.getIfPresent("current");
        if (cached != null) {
            return cached;
        }
        LocalDate today = LocalDate.now(clock);
        Indicators fresh = new Indicators(
                resolve(SELIC, () -> {
                    Point last = last(client.fetch(BcbSgsClient.SELIC_TARGET, today.minusDays(15), today));
                    return new Point(last.date(), IndicatorMath.rate(IndicatorMath.percentToFraction(last.value())));
                }),
                resolve(CDI, () -> {
                    Point last = last(client.fetch(BcbSgsClient.CDI_DAILY, today.minusDays(15), today));
                    return new Point(last.date(), IndicatorMath.annualizeDailyPercent(last.value()));
                }),
                resolve(IPCA_12M, () -> {
                    List<Point> points = client.fetch(BcbSgsClient.IPCA_MONTHLY,
                            today.withDayOfMonth(1).minusMonths(15), today);
                    if (points.size() < 12) {
                        throw new MarketDataUnavailableException("IPCA com menos de 12 meses no período");
                    }
                    List<Point> last12 = points.subList(points.size() - 12, points.size());
                    return new Point(last12.getLast().date(),
                            IndicatorMath.accumulateMonthlyPercents(last12.stream().map(Point::value).toList()));
                }));
        // Só cacheia por 24h quando tudo veio da fonte; com fallback, tenta a fonte de novo na próxima chamada.
        if (!fresh.anyStale()) {
            cache.put("current", fresh);
        }
        return fresh;
    }

    private Indicator resolve(String code, Supplier<Point> fetcher) {
        MarketSnapshot.Key key = new MarketSnapshot.Key(MarketSnapshot.Kind.INDICATOR, code);
        try {
            Point p = fetcher.get();
            MarketSnapshot snap = snapshots.findById(key)
                    .orElseGet(() -> new MarketSnapshot(MarketSnapshot.Kind.INDICATOR, code, p.value(), p.date(),
                            clock.instant()));
            snap.update(p.value(), p.date(), clock.instant());
            snapshots.save(snap);
            return new Indicator(code, p.value(), p.date(), false);
        } catch (MarketDataUnavailableException e) {
            log.warn("indicador {} indisponível na fonte, usando snapshot: {}", code, e.getMessage());
            return snapshots.findById(key)
                    .map(s -> new Indicator(code, s.getValue(), s.getReferenceDate(), true))
                    .orElseThrow(() -> new MarketDataUnavailableException(
                            "Indicador " + code + " indisponível e sem valor anterior."));
        }
    }

    private static Point last(List<Point> points) {
        return points.getLast();
    }
}
