package com.exchangedemo.market;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The universe of instruments offered by the demo exchange. */
@Component
public class InstrumentCatalog {

    private final Map<String, Instrument> bySymbol = new LinkedHashMap<>();

    public InstrumentCatalog() {
        // Stocks
        add("AAPL", "Apple Inc.", AssetClass.STOCK, "AAPL", 230, 0.28);
        add("MSFT", "Microsoft Corp.", AssetClass.STOCK, "MSFT", 420, 0.25);
        add("NVDA", "NVIDIA Corp.", AssetClass.STOCK, "NVDA", 180, 0.50);
        add("AMZN", "Amazon.com Inc.", AssetClass.STOCK, "AMZN", 220, 0.32);
        add("GOOGL", "Alphabet Inc. Class A", AssetClass.STOCK, "GOOGL", 200, 0.30);
        add("TSLA", "Tesla Inc.", AssetClass.STOCK, "TSLA", 300, 0.60);
        add("META", "Meta Platforms Inc.", AssetClass.STOCK, "META", 650, 0.38);
        add("JPM", "JPMorgan Chase & Co.", AssetClass.STOCK, "JPM", 250, 0.22);
        // ETFs
        add("SPY", "SPDR S&P 500 ETF", AssetClass.ETF, "SPY", 560, 0.16);
        add("QQQ", "Invesco QQQ Trust", AssetClass.ETF, "QQQ", 480, 0.21);
        add("IWM", "iShares Russell 2000 ETF", AssetClass.ETF, "IWM", 220, 0.22);
        add("VTI", "Vanguard Total Stock Market ETF", AssetClass.ETF, "VTI", 280, 0.16);
        add("GLD", "SPDR Gold Shares", AssetClass.ETF, "GLD", 250, 0.15);
        add("TLT", "iShares 20+ Year Treasury Bond ETF", AssetClass.ETF, "TLT", 90, 0.14);
        // Crypto
        add("BTC-USD", "Bitcoin", AssetClass.CRYPTO, "BTCUSDT", 95000, 0.55);
        add("ETH-USD", "Ethereum", AssetClass.CRYPTO, "ETHUSDT", 3500, 0.70);
        add("SOL-USD", "Solana", AssetClass.CRYPTO, "SOLUSDT", 180, 0.90);
        add("BNB-USD", "BNB", AssetClass.CRYPTO, "BNBUSDT", 600, 0.60);
        add("XRP-USD", "XRP", AssetClass.CRYPTO, "XRPUSDT", 2.5, 0.90);
        add("ADA-USD", "Cardano", AssetClass.CRYPTO, "ADAUSDT", 0.7, 0.95);
        add("DOGE-USD", "Dogecoin", AssetClass.CRYPTO, "DOGEUSDT", 0.2, 1.10);
        // FIAT currencies (all quoted as USD per 1 unit of the foreign currency)
        add("EURUSD", "Euro / US Dollar", AssetClass.FX, "EUR", 1.10, 0.08);
        add("GBPUSD", "British Pound / US Dollar", AssetClass.FX, "GBP", 1.30, 0.09);
        add("CHFUSD", "Swiss Franc / US Dollar", AssetClass.FX, "CHF", 1.18, 0.08);
        add("JPYUSD", "Japanese Yen / US Dollar", AssetClass.FX, "JPY", 0.0067, 0.10);
        add("AUDUSD", "Australian Dollar / US Dollar", AssetClass.FX, "AUD", 0.66, 0.11);
        add("HUFUSD", "Hungarian Forint / US Dollar", AssetClass.FX, "HUF", 0.0029, 0.12);
    }

    private void add(String symbol, String name, AssetClass cls, String feedSymbol, double seed, double vol) {
        bySymbol.put(symbol, new Instrument(symbol, name, cls, "USD", feedSymbol, seed, vol));
    }

    public List<Instrument> all() {
        return List.copyOf(bySymbol.values());
    }

    public List<Instrument> byAssetClass(AssetClass assetClass) {
        return bySymbol.values().stream().filter(i -> i.assetClass() == assetClass).toList();
    }

    public Optional<Instrument> find(String symbol) {
        return Optional.ofNullable(symbol == null ? null : bySymbol.get(symbol.toUpperCase()));
    }

    public Instrument require(String symbol) {
        return find(symbol).orElseThrow(() -> new IllegalArgumentException("Unknown instrument: " + symbol));
    }
}
