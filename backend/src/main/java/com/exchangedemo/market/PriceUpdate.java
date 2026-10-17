package com.exchangedemo.market;

/**
 * A price observation pushed by a feed. Optional fields may be null when the provider does not supply them;
 * the market data service then derives them (spread model, running high/low, session reference).
 */
public record PriceUpdate(
        String symbol,
        double last,
        Double bid,
        Double ask,
        Double reference,
        Double high,
        Double low,
        String source) {

    public static PriceUpdate lastOnly(String symbol, double last, String source) {
        return new PriceUpdate(symbol, last, null, null, null, null, null, source);
    }
}
