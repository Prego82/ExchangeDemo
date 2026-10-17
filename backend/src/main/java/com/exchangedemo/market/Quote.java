package com.exchangedemo.market;

import java.time.Instant;

/**
 * Point-in-time market status of an instrument.
 *
 * @param reference reference price for the change figure (previous close / 24h open / session open)
 * @param source    which feed produced the last price (BINANCE, FINNHUB, FRANKFURTER, SIMULATOR)
 */
public record Quote(
        String symbol,
        String name,
        AssetClass assetClass,
        double last,
        double bid,
        double ask,
        double reference,
        double high,
        double low,
        double change,
        double changePct,
        String source,
        Instant updatedAt) {
}
