# ExchangeDemo

[![CI](https://github.com/Prego82/ExchangeDemo/actions/workflows/ci.yml/badge.svg)](https://github.com/Prego82/ExchangeDemo/actions/workflows/ci.yml)

A demo trading platform with three parts:

1. **Market board**: live status of stocks, ETFs, crypto and FIAT currencies.
2. **Demo account**: buy and sell with $100,000 of virtual money, with positions, P&L and a trade history.
3. **Automated agents**: bots that watch the market, analyse it with technical strategies, and open and close positions on the demo account themselves.

Backend: **Java 17+ / Spring Boot 4.2**. Frontend: **Angular 22** (zoneless, signals). See [ARCHITECTURE.md](ARCHITECTURE.md) for the design.

## Prerequisites

* JDK 17+ (21 or 25 also fine)
* Maven 3.9+
* Node.js 22.12+ (24 LTS recommended) with npm

## Run

**1. Backend** (port 8080)

```bat
cd backend
mvn spring-boot:run
```

Optional live stock and ETF prices: get a free key at finnhub.io and set it before starting the backend:

```bat
set FINNHUB_API_KEY=your_key
```

To run fully offline, using simulated prices for everything:

```bat
set MARKET_MODE=SIMULATED
```

**2. Frontend** (port 4200)

```bat
cd frontend
npm install
npm start
```

Open http://localhost:4200.

## Try it

* **Market**: click any row to see its candle chart and trade it. The *Source* column shows where each price came from: BINANCE, FINNHUB or FRANKFURTER for live data, SIMULATOR otherwise.
* **Demo account**: shows equity and P&L updating live. You can close positions or reset the account.
* **Agents**: four example agents are created stopped. Press **▶ Start** on one. The *Market monitor* shows what the agent sees and why it holds, buys or sells. The *Decision log* and *Live agent activity* list every trade, stop-loss, take-profit and rejection. Use **+ New agent** to build your own: pick a strategy, its parameters, instruments, position sizing and risk limits.

| Strategy | Enters when | Exits when |
|----------|-------------|------------|
| SMA crossover | Fast SMA crosses above slow SMA | Fast SMA falls below slow SMA |
| RSI mean reversion | RSI drops below the oversold level | RSI recovers above the exit level |
| Donchian breakout | Close breaks above the N-bar high | Close breaks below the M-bar low |
| MACD momentum | MACD histogram turns positive | Histogram turns negative |

Every agent also applies its own stop-loss, take-profit and trailing stop, sizes each position as a percent of equity, and respects its cooldown and maximum open positions.

## Notes

* State is stored in `backend/data/` (H2). Delete that folder to start fresh.
* Live crypto and stock symbols need about 4–6 minutes of 10-second candles before agents start acting on them. Simulated symbols are back-filled, so agents act immediately.
* FIAT rates from the ECB are daily reference rates. FX agents are most active in `SIMULATED` mode.
* Run the tests with `mvn test` in `backend`. GitHub Actions builds and tests both apps on every push.
* Virtual money only. Nothing here is investment advice.
