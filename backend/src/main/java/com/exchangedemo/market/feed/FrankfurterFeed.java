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
import java.util.stream.Collectors;

/**
 * FIAT reference rates from Frankfurter (European Central Bank data, no API key). ECB publishes once per
 * working day, so these are daily reference rates, not tick-by-tick FX. For intraday FX plug in a paid feed
 * with the same pattern.
 */
@Component
public class FrankfurterFeed {

    private final MarketDataService market;
    private final RestClient http;
    private final String baseUrl;

    public FrankfurterFeed(MarketDataService market, RestClient marketRestClient, ExchangeProperties props) {
        this.market = market;
        this.http = marketRestClient;
        this.baseUrl = props.market().frankfurterBaseUrl();
    }

    @Scheduled(fixedDelayString = "${exchange.market.fx-poll-millis:600000}", initialDelay = 1000)
    public void poll() {
        List<Instrument> instruments = market.instrumentsForFeed(MarketDataService.FRANKFURTER);
        if (instruments.isEmpty()) {
            return;
        }
        try {
            String currencies = instruments.stream().map(Instrument::feedSymbol).collect(Collectors.joining(","));
            JsonNode body = http.get()
                    .uri(baseUrl + "/latest?from=USD&to={to}", currencies)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode rates = body == null ? null : body.path("rates");
            if (rates == null || rates.isMissingNode() || rates.isEmpty()) {
                throw new IllegalStateException("Unexpected Frankfurter response");
            }
            for (Instrument i : instruments) {
                double usdToForeign = rates.path(i.feedSymbol()).asDouble();
                if (usdToForeign > 0) {
                    // Quote as USD per one unit of foreign currency.
                    market.publish(PriceUpdate.lastOnly(i.symbol(), 1.0 / usdToForeign, MarketDataService.FRANKFURTER));
                }
            }
            market.reportFeedSuccess(MarketDataService.FRANKFURTER);
        } catch (Exception e) {
            market.reportFeedFailure(MarketDataService.FRANKFURTER, e);
        }
    }
}
