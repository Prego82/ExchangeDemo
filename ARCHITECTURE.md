# ExchangeDemo: Architecture

## 1. Goals

| # | Requirement | How it is met |
|---|-------------|---------------|
| 1 | Show the current market status for **stocks, ETFs, crypto and FIAT currencies** | `market` module: live feeds (Binance, Finnhub, Frankfurter/ECB) plus a simulator fallback. Quotes are streamed to the UI once per second over SSE. |
| 2 | A **demo account** that buys and sells these instruments | `account` module: virtual USD cash, market orders filled at the live bid/ask with per-asset-class commission, long-only positions, full trade ledger and P&L. |
| 3 | **Automated agents** that connect to the account, analyse the market and decide when to open and close positions | `agent` module: pluggable strategies (SMA crossover, RSI reversion, Donchian breakout, MACD momentum), a risk layer (stop-loss, take-profit, trailing stop, sizing, cooldown, max positions) and an engine that trades through the same `TradingGateway` port the UI uses. |

## 2. System context

```mermaid
flowchart LR
    subgraph Browser["Angular 22 SPA"]
        M[Market board]
        P[Demo account]
        A[Agents console]
    end

    subgraph Backend["Spring Boot 4.2 / Java 17+"]
        API[REST controllers<br/>/api/**]
        SSE[StreamService<br/>/api/stream SSE]
        MD[(MarketDataService<br/>quotes + candles)]
        ACC[AccountService<br/>implements TradingGateway]
        ENG[AgentEngine]
        STR[Strategies]
        DB[(H2 / JPA<br/>accounts, positions,<br/>trades, agents)]
        F1[BinanceFeed]
        F2[FinnhubFeed]
        F3[FrankfurterFeed]
        SIM[SimulatedMarketFeed]
    end

    Binance[(Binance public API)] --> F1
    Finnhub[(Finnhub API)] --> F2
    ECB[(Frankfurter / ECB)] --> F3
    F1 & F2 & F3 & SIM -->|PriceUpdate| MD
    MD --> ACC
    MD --> ENG
    ENG --> STR
    ENG -->|TradingGateway| ACC
    ACC --> DB
    ENG --> DB
    API --> ACC & MD & ENG
    MD & ACC & ENG -.events.-> SSE
    Browser -->|HTTP JSON| API
    SSE -->|quotes, trades, decisions| Browser
```

## 3. Module breakdown (backend `com.exchangedemo`)

| Package | Responsibility | Key types |
|---------|----------------|-----------|
| `market` | Instrument catalogue, current quotes, OHLC candle history, feed routing and health | `InstrumentCatalog`, `MarketDataService`, `CandleSeries`, `Quote`, `PriceUpdate` |
| `market.feed` | Adapters to external data sources plus the simulator. Each feed only *pushes* `PriceUpdate`s, so adding a provider never touches consumers. | `BinanceFeed`, `FinnhubFeed`, `FrankfurterFeed`, `SimulatedMarketFeed` |
| `account` | Demo brokerage: order validation, fills, cash, positions, cost basis, realised and unrealised P&L | `TradingGateway` (port), `AccountService`, `Account`, `Position`, `Trade` |
| `agent` | Agent configuration, the evaluation engine, risk management, decision log and market monitor | `AgentDefinition`, `AgentEngine`, `AgentService` |
| `agent.strategy` | Stateless signal generators plus indicator maths | `TradingStrategy`, `Indicators`, 4 strategy implementations |
| `stream` | Server-Sent Events fan-out of quotes, trades and agent decisions | `StreamService` |
| `api` | REST and SSE endpoints, RFC 9457 error mapping | `MarketController`, `AccountController`, `AgentController` |

### Dependency rule

`api → agent → account → market`. Strategies depend only on `market` data types. Agents never touch repositories or entities to trade: they go through `TradingGateway`.

## 4. Key design decisions

1. **Agents trade through a port (`TradingGateway`), not internals.** Today the gateway is the in-process `AccountService`. Because agents depend only on the interface, they can later run as separate processes or services: write an HTTP implementation of the port against `POST /api/accounts/{id}/orders` and nothing in the strategy or engine code changes. This is the literal "agents connecting to the account" boundary.

2. **Strategy and risk are separate.** A `TradingStrategy` returns only `BUY`, `SELL` or `HOLD` with a reason and its indicator values. Sizing (percent of equity), the max open positions limit, cooldowns, and the exits (stop-loss, take-profit, trailing stop) live in `AgentEngine`. Risk exits are always checked first. This makes strategies small, testable and swappable, and every agent gets the same risk discipline.

3. **Position ownership.** Each `Position` records `ownerAgentId`. An agent manages only the positions it opened, and never sells or adds to a manual position or another agent's position. You can still close any position by hand. This prevents two agents from fighting over one holding.

4. **Signals use completed candles only.** Strategies see closed bars (default 10 s), so a signal cannot flicker within a bar. Risk exits use the live bid, so a stop-loss reacts immediately.

5. **Realistic fills.** Buys fill at the ask and sells at the bid, using real Binance bid/ask where available and otherwise a per-asset-class spread model. Commission is charged per asset class. Average price is the cost basis including the opening fee, so realised P&L is net of all costs.

6. **Consistency under concurrency.** Orders for one account are serialised by a per-account lock held around the whole DB transaction, plus an optimistic `@Version` on `Account`. Several agents and the UI therefore cannot overdraw cash.

7. **Feeds are resilient.** Every instrument has an assigned feed. If a live feed fails 3 times in a row, its instruments fall back to the simulator automatically and switch back when the feed recovers. The UI shows each quote's source and each feed's health, so simulated prices are never passed off as live.

8. **Push, not poll, to the browser.** One SSE connection carries quotes every tick and events as they happen. SSE is one-way, passes through proxies, reconnects by itself and needs no client library.

## 5. Market data sources

| Asset class | Source (LIVE mode) | Notes |
|-------------|--------------------|-------|
| Crypto | Binance public market-data API (`data-api.binance.vision`) | No key needed. Real bid/ask and 24 h change. Polled every 3 s. |
| Stocks / ETFs | Finnhub `/quote` | Needs the free `FINNHUB_API_KEY` (60 calls/min). Polled every 20 s. Change is vs. the previous close. Without a key these instruments are simulated. |
| FIAT | Frankfurter v1 (`api.frankfurter.dev/v1`, ECB reference rates) | No key needed. Daily reference rates, not tick data. For intraday FX, plug in a paid feed using the same adapter pattern. |
| Any | Simulator | Regime-switching GBM with mean reversion and accelerated time (`sim-speed`). It also back-fills history so agents can act immediately. |

Set `MARKET_MODE=SIMULATED` to run fully offline.

## 6. Agent decision loop (every 5 s per running agent)

```mermaid
flowchart TD
    S[For each watched symbol] --> O{Position held?}
    O -- by someone else --> X[Skip: not mine]
    O -- mine --> R{Risk exit?<br/>stop-loss / take-profit / trailing}
    R -- yes --> SELL1[SELL all via TradingGateway]
    R -- no --> W
    O -- none --> W{Enough closed candles?}
    W -- no --> WAIT[Monitor: WAIT n/m bars]
    W -- yes --> SIG[strategy.evaluate]
    SIG -- BUY & flat --> CHK{Cooldown? Max positions?<br/>Cash?}
    CHK -- ok --> BUY[BUY allocation% of equity]
    CHK -- blocked --> REJ[Log REJECTED]
    SIG -- SELL & in position --> SELL2[SELL all]
    SIG -- HOLD --> MON[Update monitor]
```

An agent also keeps applying its risk exits to positions it opened in symbols it no longer watches (after its configuration is edited), so an open position is never left without a stop.

Every action, rejection and error goes to the agent's decision log, which is pushed live to the UI. Executed trades are stored with the agent's id, name and reason.

## 7. REST API

| Method | Path | Purpose |
|--------|------|---------|
| GET | `/api/market/instruments?assetClass=` | Instrument universe |
| GET | `/api/market/quotes` | All current quotes |
| GET | `/api/market/quotes/{symbol}` | One quote |
| GET | `/api/market/candles/{symbol}` | OHLC history including the bar in progress |
| GET | `/api/market/status` | Mode and feed health |
| GET | `/api/accounts` | Accounts |
| GET | `/api/accounts/{id}/portfolio` | Cash, positions, equity, P&L |
| GET | `/api/accounts/{id}/trades?limit=` | Trade ledger |
| POST | `/api/accounts/{id}/orders` | `{symbol, side, quantity?, notional?}` market order |
| POST | `/api/accounts/{id}/reset` | Restore starting cash and clear history |
| GET/POST | `/api/agents` | List / create agents |
| GET/PUT/DELETE | `/api/agents/{id}` | Read / update / delete |
| POST | `/api/agents/{id}/start`, `/stop` | Lifecycle |
| GET | `/api/agents/{id}/monitor` | The agent's latest evaluation per symbol |
| GET | `/api/agents/{id}/decisions`, `/api/agents/decisions` | Decision logs |
| GET | `/api/agents/strategies` | Available strategies and default parameters |
| GET | `/api/stream` | SSE events: `quotes`, `trade`, `decision`, `account-reset` |

Errors are returned as RFC 9457 `ProblemDetail`: 400 for invalid input, 422 for a rejected order.

## 8. Frontend (Angular 22, standalone components, signals, zoneless)

```
src/app
├── core/            api.service, stream.service (SSE → signals), account.store (live re-valuation), models
├── shared/          order-ticket, candle-chart (pure SVG), sparkline, format pipes
└── pages/           market.page, portfolio.page, agents.page, agent-form
```

* State is held in Angular **signals**, and change detection is **zoneless** (no zone.js): signal updates alone drive rendering. Live quotes come from a single `EventSource`. The portfolio is re-valued locally on every tick and re-fetched from the server after each trade.
* No charting or UI library is used, which keeps the dependency surface to Angular and RxJS.
* In development, `/api` is proxied to `localhost:8080` (`proxy.conf.json`).

## 9. Path to production

| Area | Demo choice | Production step |
|------|-------------|-----------------|
| Persistence | H2 file DB, `ddl-auto=update` | PostgreSQL plus Flyway migrations; store candles in a time-series DB if history is needed |
| Market data | Free / public polled REST | Licensed streaming feeds (WebSocket) per venue; normalise into the same `PriceUpdate` |
| Build | GitHub Actions: `mvn verify` and `ng build` on every push | Add container images, dependency scanning and a deploy stage |
| Agents | In-process `@Scheduled` loop | Out-of-process workers using an HTTP or message-bus `TradingGateway`; one consumer per agent; Kafka for quote fan-out |
| Orders | Market only, long-only, instant fill | Order book or limit/stop orders, partial fills, shorting with margin rules |
| Security | None (single local demo user) | Spring Security + OAuth2/OIDC, per-user accounts, agent ownership checks |
| Observability | Actuator health, logs | Micrometer metrics (fills, P&L, feed latency), tracing, alerting on feed fallback |
| Backtesting | Not included | Run the same `TradingStrategy` over stored candles to validate parameters before going live |
