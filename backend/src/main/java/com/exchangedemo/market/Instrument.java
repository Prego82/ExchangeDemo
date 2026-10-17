package com.exchangedemo.market;

/**
 * A tradable instrument. All instruments are quoted in USD so the demo account needs a single cash currency.
 *
 * @param symbol     internal symbol used by the API and UI (e.g. AAPL, BTC-USD, EURUSD)
 * @param feedSymbol symbol used by the live data provider (e.g. BTCUSDT on Binance, EUR on Frankfurter)
 * @param seedPrice  starting price for the simulator, used until a live price arrives
 * @param annualVol  annualised volatility used by the simulator
 */
public record Instrument(
        String symbol,
        String name,
        AssetClass assetClass,
        String currency,
        String feedSymbol,
        double seedPrice,
        double annualVol) {
}
