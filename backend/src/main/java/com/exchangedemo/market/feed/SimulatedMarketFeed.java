package com.exchangedemo.market.feed;

import com.exchangedemo.config.ExchangeProperties;
import com.exchangedemo.market.Instrument;
import com.exchangedemo.market.InstrumentCatalog;
import com.exchangedemo.market.MarketDataService;
import com.exchangedemo.market.PriceUpdate;
import jakarta.annotation.PostConstruct;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Regime-switching geometric Brownian motion with mild mean reversion. Drives every instrument that has no
 * live feed (or whose live feed is down), and makes the whole platform usable offline. Time is accelerated
 * by {@code exchange.market.sim-speed} so trends and reversals appear within minutes.
 */
@Component
public class SimulatedMarketFeed {

    private static final double TRADING_SECONDS_PER_YEAR = 252 * 6.5 * 3600;
    private static final double REGIME_DRIFT_IN_SIGMAS = 4.0;
    private static final double REGIME_SWITCH_PROBABILITY = 1.0 / 150;
    private static final double MEAN_REVERSION = 3.0;

    private final MarketDataService market;
    private final InstrumentCatalog catalog;
    private final ExchangeProperties.Market config;
    private final Random random = new Random();
    private final Map<String, Integer> regime = new ConcurrentHashMap<>();

    public SimulatedMarketFeed(MarketDataService market, InstrumentCatalog catalog, ExchangeProperties props) {
        this.market = market;
        this.catalog = catalog;
        this.config = props.market();
    }

    /** Pre-generate history for simulator-assigned instruments so agents can act immediately. */
    @PostConstruct
    void backfill() {
        long interval = market.candleIntervalMs();
        int stepsPerCandle = (int) Math.max(1, interval / config.tickMillis());
        long start = System.currentTimeMillis() - (long) config.historySize() * interval;
        for (Instrument i : catalog.all()) {
            if (!MarketDataService.SIMULATOR.equals(market.assignedFeed(i))) {
                continue;
            }
            double price = i.seedPrice();
            for (int c = 0; c < config.historySize(); c++) {
                for (int s = 0; s < stepsPerCandle; s++) {
                    price = step(i, price);
                    market.backfill(i.symbol(), price, start + c * interval + s * config.tickMillis());
                }
            }
            market.setLastPrice(i.symbol(), price);
        }
    }

    @Scheduled(fixedRateString = "${exchange.market.tick-millis:1000}", initialDelay = 1000)
    public void tick() {
        for (Instrument i : catalog.all()) {
            if (market.isSimulated(i)) {
                double next = step(i, market.requireQuote(i.symbol()).last());
                market.publish(PriceUpdate.lastOnly(i.symbol(), next, MarketDataService.SIMULATOR));
            }
        }
    }

    private double step(Instrument i, double price) {
        int r = regime.computeIfAbsent(i.symbol(), k -> random.nextBoolean() ? 1 : -1);
        if (random.nextDouble() < REGIME_SWITCH_PROBABILITY) {
            r = -r;
            regime.put(i.symbol(), r);
        }
        double sigma = i.annualVol();
        double dt = (config.tickMillis() / 1000.0) * config.simSpeed() / TRADING_SECONDS_PER_YEAR;
        double drift = r * REGIME_DRIFT_IN_SIGMAS * sigma + MEAN_REVERSION * Math.log(i.seedPrice() / price);
        double logReturn = (drift - 0.5 * sigma * sigma) * dt + sigma * Math.sqrt(dt) * random.nextGaussian();
        return price * Math.exp(logReturn);
    }
}
