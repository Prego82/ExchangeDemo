package com.exchangedemo.market;

import com.exchangedemo.config.ExchangeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single source of truth for current market status. Feeds push {@link PriceUpdate}s in; the UI, the account
 * (for fills and valuation) and the agents (for signals) read quotes and candles out.
 */
@Service
public class MarketDataService {

    public static final String SIMULATOR = "SIMULATOR";
    public static final String BINANCE = "BINANCE";
    public static final String FINNHUB = "FINNHUB";
    public static final String FRANKFURTER = "FRANKFURTER";

    /** After this many consecutive failures a live feed's instruments are handed to the simulator. */
    private static final int FAILURES_BEFORE_FALLBACK = 3;

    private static final Logger log = LoggerFactory.getLogger(MarketDataService.class);

    private final InstrumentCatalog catalog;
    private final ExchangeProperties.Market config;
    private final Map<String, State> states = new ConcurrentHashMap<>();
    private final Map<String, CandleSeries> series = new ConcurrentHashMap<>();
    private final Map<String, FeedState> feeds = new ConcurrentHashMap<>();

    public MarketDataService(InstrumentCatalog catalog, ExchangeProperties props) {
        this.catalog = catalog;
        this.config = props.market();
        long intervalMs = config.candleSeconds() * 1000L;
        for (Instrument i : catalog.all()) {
            State s = new State();
            s.last = s.reference = s.high = s.low = i.seedPrice();
            applySpread(s, i);
            s.source = "SEED";
            s.updatedAt = Instant.now();
            states.put(i.symbol(), s);
            series.put(i.symbol(), new CandleSeries(intervalMs, config.historySize()));
        }
        log.info("Market data mode: {}", config.mode());
    }

    // ---------------------------------------------------------------- feed routing

    public boolean isLive() {
        return config.mode() == ExchangeProperties.Mode.LIVE;
    }

    /** Which feed is responsible for an instrument under the current configuration. */
    public String assignedFeed(Instrument i) {
        if (!isLive()) {
            return SIMULATOR;
        }
        return switch (i.assetClass()) {
            case CRYPTO -> BINANCE;
            case FX -> FRANKFURTER;
            case STOCK, ETF -> hasText(config.finnhubApiKey()) ? FINNHUB : SIMULATOR;
        };
    }

    /** True when the simulator should drive this instrument (by assignment, or because its live feed is down). */
    public boolean isSimulated(Instrument i) {
        String feed = assignedFeed(i);
        if (SIMULATOR.equals(feed)) {
            return true;
        }
        FeedState fs = feeds.get(feed);
        return fs != null && fs.consecutiveFailures >= FAILURES_BEFORE_FALLBACK;
    }

    public List<Instrument> instrumentsForFeed(String feed) {
        return catalog.all().stream().filter(i -> feed.equals(assignedFeed(i))).toList();
    }

    public void reportFeedSuccess(String feed) {
        FeedState fs = feeds.computeIfAbsent(feed, k -> new FeedState());
        if (fs.consecutiveFailures >= FAILURES_BEFORE_FALLBACK) {
            log.info("Feed {} recovered", feed);
        }
        fs.consecutiveFailures = 0;
        fs.lastSuccess = Instant.now();
        fs.lastError = null;
    }

    public void reportFeedFailure(String feed, Exception e) {
        FeedState fs = feeds.computeIfAbsent(feed, k -> new FeedState());
        fs.consecutiveFailures++;
        fs.lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
        if (fs.consecutiveFailures == FAILURES_BEFORE_FALLBACK) {
            log.warn("Feed {} failed {} times, falling back to simulator: {}", feed, fs.consecutiveFailures, fs.lastError);
        }
    }

    public List<FeedHealth> feedHealth() {
        Map<String, FeedHealth> out = new LinkedHashMap<>();
        for (Instrument i : catalog.all()) {
            String feed = assignedFeed(i);
            FeedState fs = feeds.get(feed);
            out.computeIfAbsent(feed, f -> SIMULATOR.equals(f)
                    ? new FeedHealth(f, true, 0, Instant.now(), null)
                    : new FeedHealth(f,
                    fs != null && fs.consecutiveFailures < FAILURES_BEFORE_FALLBACK && fs.lastSuccess != null,
                    fs == null ? 0 : fs.consecutiveFailures,
                    fs == null ? null : fs.lastSuccess,
                    fs == null ? "waiting for first poll" : fs.lastError));
        }
        return List.copyOf(out.values());
    }

    // ---------------------------------------------------------------- writes

    public void publish(PriceUpdate u) {
        Instrument instrument = catalog.find(u.symbol()).orElse(null);
        State s = states.get(u.symbol());
        if (instrument == null || s == null || !(u.last() > 0) || Double.isNaN(u.last())) {
            return;
        }
        Instant now = Instant.now();
        synchronized (s) {
            boolean firstLive = "SEED".equals(s.source);
            s.last = u.last();
            if (u.bid() != null && u.ask() != null && u.bid() > 0 && u.ask() >= u.bid()) {
                s.bid = u.bid();
                s.ask = u.ask();
            } else {
                applySpread(s, instrument);
            }
            if (u.reference() != null && u.reference() > 0) {
                s.reference = u.reference();
            } else if (firstLive) {
                s.reference = u.last();
            }
            if (u.high() != null && u.low() != null && u.high() > 0) {
                s.high = u.high();
                s.low = u.low();
            } else {
                if (firstLive) {
                    s.high = s.low = u.last();
                }
                s.high = Math.max(s.high, u.last());
                s.low = Math.min(s.low, u.last());
            }
            s.source = u.source();
            s.updatedAt = now;
        }
        series.get(u.symbol()).add(u.last(), now.toEpochMilli());
    }

    /** Seed historical candles (used by the simulator so agents do not need a long warm-up). */
    public void backfill(String symbol, double price, long timestampMs) {
        CandleSeries cs = series.get(symbol);
        if (cs != null) {
            cs.add(price, timestampMs);
        }
    }

    public void setLastPrice(String symbol, double price) {
        State s = states.get(symbol);
        if (s != null) {
            synchronized (s) {
                s.last = s.reference = s.high = s.low = price;
                applySpread(s, catalog.require(symbol));
            }
        }
    }

    // ---------------------------------------------------------------- reads

    public Optional<Quote> quote(String symbol) {
        Instrument i = catalog.find(symbol).orElse(null);
        if (i == null) {
            return Optional.empty();
        }
        return Optional.of(toQuote(i, states.get(i.symbol())));
    }

    public Quote requireQuote(String symbol) {
        return quote(symbol).orElseThrow(() -> new IllegalArgumentException("No quote for " + symbol));
    }

    public List<Quote> quotes() {
        return catalog.all().stream().map(i -> toQuote(i, states.get(i.symbol()))).toList();
    }

    public List<Quote> quotes(Collection<String> symbols) {
        return symbols.stream().map(this::quote).flatMap(Optional::stream).toList();
    }

    public List<Candle> candles(String symbol, boolean includeCurrent) {
        CandleSeries cs = series.get(catalog.require(symbol).symbol());
        return includeCurrent ? cs.allCandles() : cs.closedCandles();
    }

    public long candleIntervalMs() {
        return config.candleSeconds() * 1000L;
    }

    // ---------------------------------------------------------------- helpers

    private static Quote toQuote(Instrument i, State s) {
        synchronized (s) {
            double change = s.last - s.reference;
            double pct = s.reference > 0 ? change / s.reference * 100.0 : 0.0;
            return new Quote(i.symbol(), i.name(), i.assetClass(), s.last, s.bid, s.ask, s.reference,
                    s.high, s.low, change, pct, s.source, s.updatedAt);
        }
    }

    private static void applySpread(State s, Instrument i) {
        double half = s.last * i.assetClass().halfSpreadBps() / 10_000.0;
        s.bid = s.last - half;
        s.ask = s.last + half;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static final class State {
        double last, bid, ask, reference, high, low;
        String source;
        Instant updatedAt;
    }

    private static final class FeedState {
        volatile int consecutiveFailures;
        volatile Instant lastSuccess;
        volatile String lastError;
    }
}
