package com.exchangedemo.market.feed;

import com.exchangedemo.config.ExchangeProperties;
import com.exchangedemo.market.Instrument;
import com.exchangedemo.market.MarketDataService;
import com.exchangedemo.market.PriceUpdate;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Stock and ETF quotes from Finnhub (free tier: 60 calls/minute, needs FINNHUB_API_KEY).
 * One call per symbol; with 14 symbols and a 20 s interval this stays at ~42 calls/minute.
 * The change figure is versus the previous close.
 */
@Component
public class FinnhubFeed {

    private final MarketDataService market;
    private final RestClient http;
    private final String baseUrl;
    private final String apiKey;

    public FinnhubFeed(MarketDataService market, RestClient marketRestClient, ExchangeProperties props) {
        this.market = market;
        this.http = marketRestClient;
        this.baseUrl = props.market().finnhubBaseUrl();
        this.apiKey = props.market().finnhubApiKey();
    }

    @Scheduled(fixedDelayString = "${exchange.market.stock-poll-millis:20000}", initialDelay = 1500)
    public void poll() {
        List<Instrument> instruments = market.instrumentsForFeed(MarketDataService.FINNHUB);
        if (instruments.isEmpty()) {
            return;
        }
        int ok = 0;
        Exception lastError = null;
        for (Instrument i : instruments) {
            try {
                JsonNode q = http.get()
                        .uri(baseUrl + "/api/v1/quote?symbol={s}&token={t}", i.feedSymbol(), apiKey)
                        .retrieve()
                        .body(JsonNode.class);
                double last = q == null ? 0 : q.path("c").asDouble();
                if (last <= 0) {
                    throw new IllegalStateException("No price for " + i.feedSymbol());
                }
                market.publish(new PriceUpdate(i.symbol(), last, null, null,
                        q.path("pc").asDouble(), q.path("h").asDouble(), q.path("l").asDouble(),
                        MarketDataService.FINNHUB));
                ok++;
            } catch (Exception e) {
                lastError = e;
            }
        }
        if (ok > 0) {
            market.reportFeedSuccess(MarketDataService.FINNHUB);
        } else if (lastError != null) {
            market.reportFeedFailure(MarketDataService.FINNHUB, lastError);
        }
    }
}
