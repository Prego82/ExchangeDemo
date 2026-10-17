package com.exchangedemo.api;

import com.exchangedemo.market.AssetClass;
import com.exchangedemo.market.Candle;
import com.exchangedemo.market.FeedHealth;
import com.exchangedemo.market.Instrument;
import com.exchangedemo.market.InstrumentCatalog;
import com.exchangedemo.market.MarketDataService;
import com.exchangedemo.market.Quote;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/market")
public class MarketController {

    private final InstrumentCatalog catalog;
    private final MarketDataService market;

    public MarketController(InstrumentCatalog catalog, MarketDataService market) {
        this.catalog = catalog;
        this.market = market;
    }

    @GetMapping("/instruments")
    public List<Instrument> instruments(@RequestParam(required = false) AssetClass assetClass) {
        return assetClass == null ? catalog.all() : catalog.byAssetClass(assetClass);
    }

    @GetMapping("/quotes")
    public List<Quote> quotes() {
        return market.quotes();
    }

    @GetMapping("/quotes/{symbol}")
    public Quote quote(@PathVariable String symbol) {
        return market.requireQuote(symbol);
    }

    @GetMapping("/candles/{symbol}")
    public List<Candle> candles(@PathVariable String symbol) {
        return market.candles(symbol, true);
    }

    @GetMapping("/status")
    public MarketStatus status() {
        return new MarketStatus(market.isLive() ? "LIVE" : "SIMULATED", market.candleIntervalMs() / 1000, market.feedHealth());
    }

    public record MarketStatus(String mode, long candleSeconds, List<FeedHealth> feeds) {
    }
}
