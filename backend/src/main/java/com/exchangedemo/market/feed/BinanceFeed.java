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
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Crypto prices from Binance's public market-data endpoint (no API key). USDT pairs are treated as USD.
 * Uses the 24h ticker so the change figure is the 24h change, with real best bid/ask.
 */
@Component
public class BinanceFeed {

    private final MarketDataService market;
    private final RestClient http;
    private final String baseUrl;

    public BinanceFeed(MarketDataService market, RestClient marketRestClient, ExchangeProperties props) {
        this.market = market;
        this.http = marketRestClient;
        this.baseUrl = props.market().binanceBaseUrl();
    }

    @Scheduled(fixedDelayString = "${exchange.market.crypto-poll-millis:3000}", initialDelay = 500)
    public void poll() {
        List<Instrument> instruments = market.instrumentsForFeed(MarketDataService.BINANCE);
        if (instruments.isEmpty()) {
            return;
        }
        try {
            Map<String, Instrument> byFeedSymbol = instruments.stream()
                    .collect(Collectors.toMap(Instrument::feedSymbol, Function.identity()));
            String symbolsParam = instruments.stream()
                    .map(i -> "\"" + i.feedSymbol() + "\"")
                    .collect(Collectors.joining(",", "[", "]"));
            JsonNode body = http.get()
                    .uri(baseUrl + "/api/v3/ticker/24hr?symbols={symbols}", symbolsParam)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null || !body.isArray()) {
                throw new IllegalStateException("Unexpected Binance response");
            }
            for (JsonNode t : body) {
                Instrument i = byFeedSymbol.get(t.path("symbol").asText());
                if (i == null) {
                    continue;
                }
                market.publish(new PriceUpdate(i.symbol(),
                        t.path("lastPrice").asDouble(),
                        t.path("bidPrice").asDouble(),
                        t.path("askPrice").asDouble(),
                        t.path("openPrice").asDouble(),
                        t.path("highPrice").asDouble(),
                        t.path("lowPrice").asDouble(),
                        MarketDataService.BINANCE));
            }
            market.reportFeedSuccess(MarketDataService.BINANCE);
        } catch (Exception e) {
            market.reportFeedFailure(MarketDataService.BINANCE, e);
        }
    }
}
