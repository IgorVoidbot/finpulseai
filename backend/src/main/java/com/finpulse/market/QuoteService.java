package com.finpulse.market;

import com.finpulse.config.TimeConfig;
import com.finpulse.shared.money.Money;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cotações com cache de 15 min por ticker e fallback para o último preço persistido ({@code stale = true}).
 * Ticker sem cotação e sem snapshot simplesmente não aparece no resultado (o alocador o ignora).
 */
@Service
public class QuoteService {

    private static final Logger log = LoggerFactory.getLogger(QuoteService.class);

    public record Quote(String ticker, BigDecimal price, LocalDate asOf, boolean stale) {
    }

    private final BrapiClient client;
    private final MarketSnapshotRepository snapshots;
    private final Clock clock;
    private final Cache<String, Quote> cache;

    public QuoteService(BrapiClient client, MarketSnapshotRepository snapshots, MarketProperties props, Clock clock) {
        this.client = client;
        this.snapshots = snapshots;
        this.clock = clock;
        this.cache = Caffeine.newBuilder().expireAfterWrite(props.brapi().cacheTtl()).maximumSize(1_000).build();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Map<String, Quote> quotes(Collection<String> tickers) {
        Set<String> wanted = new LinkedHashSet<>();
        tickers.forEach(t -> wanted.add(BrapiClient.normalizeTicker(t)));
        Map<String, Quote> result = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (String t : wanted) {
            Quote cached = cache.getIfPresent(t);
            if (cached != null) {
                result.put(t, cached);
            } else {
                missing.add(t);
            }
        }
        if (missing.isEmpty()) {
            return result;
        }

        Map<String, BrapiClient.RawQuote> fetched = client.fetch(missing);
        Map<MarketSnapshot.Key, MarketSnapshot> existing = new LinkedHashMap<>();
        snapshots.findAllByKindAndCodeIn(MarketSnapshot.Kind.QUOTE, missing)
                .forEach(s -> existing.put(new MarketSnapshot.Key(MarketSnapshot.Kind.QUOTE, s.getCode()), s));
        LocalDate today = LocalDate.now(clock);

        for (String t : missing) {
            MarketSnapshot.Key key = new MarketSnapshot.Key(MarketSnapshot.Kind.QUOTE, t);
            BrapiClient.RawQuote raw = fetched.get(t);
            if (raw != null) {
                BigDecimal price = Money.normalize(raw.price());
                LocalDate asOf = raw.marketTime() == null ? today
                        : raw.marketTime().atZone(TimeConfig.BRAZIL).toLocalDate();
                MarketSnapshot snap = existing.get(key);
                if (snap == null) {
                    snap = new MarketSnapshot(MarketSnapshot.Kind.QUOTE, t, price, asOf, clock.instant());
                } else {
                    snap.update(price, asOf, clock.instant());
                }
                snapshots.save(snap);
                Quote q = new Quote(t, price, asOf, false);
                cache.put(t, q);
                result.put(t, q);
            } else if (existing.containsKey(key)) {
                MarketSnapshot s = existing.get(key);
                result.put(t, new Quote(t, Money.normalize(s.getValue()), s.getReferenceDate(), true));
            } else {
                log.warn("cotação indisponível e sem snapshot: {}", t);
            }
        }
        return result;
    }
}
