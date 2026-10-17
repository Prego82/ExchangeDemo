package com.exchangedemo.market;

/**
 * Tradable asset classes. Each class carries its own trading-cost model
 * (half-spread used when the feed gives no bid/ask, and commission), both in basis points.
 */
public enum AssetClass {
    STOCK(2.0, 5.0),
    ETF(1.0, 3.0),
    CRYPTO(5.0, 10.0),
    FX(0.8, 2.0);

    private final double halfSpreadBps;
    private final double feeBps;

    AssetClass(double halfSpreadBps, double feeBps) {
        this.halfSpreadBps = halfSpreadBps;
        this.feeBps = feeBps;
    }

    public double halfSpreadBps() {
        return halfSpreadBps;
    }

    public double feeBps() {
        return feeBps;
    }
}
