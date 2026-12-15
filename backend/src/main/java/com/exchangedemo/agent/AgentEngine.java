package com.exchangedemo.agent;

import com.exchangedemo.account.Dtos.OrderRequest;
import com.exchangedemo.account.Dtos.PortfolioView;
import com.exchangedemo.account.Dtos.PositionView;
import com.exchangedemo.account.Dtos.TradeView;
import com.exchangedemo.account.Side;
import com.exchangedemo.account.TradingGateway;
import com.exchangedemo.agent.AgentDtos.AgentDecision;
import com.exchangedemo.agent.AgentDtos.AgentDecisionEvent;
import com.exchangedemo.agent.AgentDtos.DecisionType;
import com.exchangedemo.agent.AgentDtos.SymbolMonitor;
import com.exchangedemo.agent.strategy.StrategyType;
import com.exchangedemo.agent.strategy.TradingStrategy;
import com.exchangedemo.agent.strategy.TradingStrategy.Action;
import com.exchangedemo.agent.strategy.TradingStrategy.Signal;
import com.exchangedemo.agent.strategy.TradingStrategy.Snapshot;
import com.exchangedemo.market.Candle;
import com.exchangedemo.market.MarketDataService;
import com.exchangedemo.market.Quote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Runs every RUNNING agent on a fixed cadence. For each watched instrument an agent:
 * <ol>
 *   <li>applies risk exits to positions it owns (stop-loss, take-profit, trailing stop);</li>
 *   <li>asks its strategy for a signal on completed candles;</li>
 *   <li>sizes and sends orders through the {@link TradingGateway} — the same port the UI uses.</li>
 * </ol>
 */
@Component
public class AgentEngine {

    private static final Logger log = LoggerFactory.getLogger(AgentEngine.class);
    private static final int DECISION_LOG_SIZE = 300;
    private static final BigDecimal MIN_ORDER_USD = BigDecimal.ONE;
    /** Leave room for the commission when sizing from available cash. */
    private static final BigDecimal CASH_BUFFER = new BigDecimal("0.995");

    private final AgentRepository agents;
    private final TradingGateway gateway;
    private final MarketDataService market;
    private final ApplicationEventPublisher events;
    private final Map<StrategyType, TradingStrategy> strategies = new EnumMap<>(StrategyType.class);

    private final AtomicLong sequence = new AtomicLong();
    private final Map<Long, Deque<AgentDecision>> decisions = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, SymbolMonitor>> monitors = new ConcurrentHashMap<>();
    private final Map<String, Double> peakPrices = new ConcurrentHashMap<>();
    private final Map<String, Instant> lastTradeAt = new ConcurrentHashMap<>();

    public AgentEngine(AgentRepository agents, TradingGateway gateway, MarketDataService market,
                       ApplicationEventPublisher events, List<TradingStrategy> strategyBeans) {
        this.agents = agents;
        this.gateway = gateway;
        this.market = market;
        this.events = events;
        strategyBeans.forEach(s -> strategies.put(s.type(), s));
    }

    public TradingStrategy strategy(StrategyType type) {
        TradingStrategy s = strategies.get(type);
        if (s == null) {
            throw new IllegalArgumentException("Unsupported strategy " + type);
        }
        return s;
    }

    public List<TradingStrategy> strategies() {
        return List.copyOf(strategies.values());
    }

    @Scheduled(fixedDelayString = "${exchange.agents.evaluation-millis:5000}", initialDelay = 3000)
    public void runCycle() {
        for (AgentDefinition agent : agents.findByStatus(AgentDefinition.Status.RUNNING)) {
            try {
                evaluate(agent);
            } catch (Exception e) {
                log.warn("Agent {} cycle failed", agent.getName(), e);
                record(agent, null, DecisionType.ERROR, e.getMessage(), null, null);
            }
        }
    }

    void evaluate(AgentDefinition agent) {
        TradingStrategy strategy = strategy(agent.getStrategy());
        Map<String, Double> params = strategy.resolve(agent.getParams());
        int required = strategy.requiredBars(params);

        PortfolioView portfolio = gateway.portfolio(agent.getAccountId());
        Map<String, PositionView> positions = portfolio.positions().stream()
                .collect(Collectors.toMap(PositionView::symbol, Function.identity()));
        BigDecimal cash = portfolio.cash();
        long owned = portfolio.positions().stream().filter(p -> agent.getId().equals(p.ownerAgentId())).count();

        // Positions this agent opened in symbols it no longer watches (its config was edited) still get
        // stop-loss / take-profit / trailing-stop protection, but no new strategy signals.
        for (PositionView orphan : portfolio.positions()) {
            if (agent.getId().equals(orphan.ownerAgentId()) && !agent.getSymbols().contains(orphan.symbol())) {
                Optional<Quote> q = market.quote(orphan.symbol());
                if (q.isPresent() && applyRiskExits(agent, orphan, q.get())) {
                    owned--;
                    cash = cash.add(orphan.marketValue());
                }
            }
        }

        for (String symbol : agent.getSymbols()) {
            Optional<Quote> maybeQuote = market.quote(symbol);
            if (maybeQuote.isEmpty()) {
                continue;
            }
            Quote quote = maybeQuote.get();
            PositionView pos = positions.get(symbol);
            boolean mine = pos != null && agent.getId().equals(pos.ownerAgentId());

            if (pos != null && !mine) {
                monitor(agent, symbol, "HOLD", "Position managed manually or by another agent — not touching it",
                        Map.of(), quote.last(), false, 0, required);
                continue;
            }

            // 1. Risk exits take priority over strategy signals.
            if (mine && applyRiskExits(agent, pos, quote)) {
                owned--;
                cash = cash.add(pos.marketValue());
                continue;
            }

            // 2. Strategy signal on completed candles.
            List<Candle> candles = market.candles(symbol, false);
            if (candles.size() < required) {
                monitor(agent, symbol, "WAIT", "Collecting data: %d / %d bars".formatted(candles.size(), required),
                        Map.of(), quote.last(), mine, candles.size(), required);
                continue;
            }
            Snapshot snapshot = new Snapshot(symbol, quote,
                    candles.stream().mapToDouble(Candle::close).toArray(),
                    candles.stream().mapToDouble(Candle::high).toArray(),
                    candles.stream().mapToDouble(Candle::low).toArray());
            Signal signal = strategy.evaluate(snapshot, mine, params);
            monitor(agent, symbol, signal.action().name(), signal.reason(), signal.indicators(), quote.last(), mine,
                    candles.size(), required);

            // 3. Act.
            if (signal.action() == Action.BUY && !mine) {
                if (inCooldown(agent, symbol)) {
                    continue;
                }
                if (owned >= agent.getMaxOpenPositions()) {
                    record(agent, symbol, DecisionType.REJECTED,
                            "Buy signal ignored: max open positions (%d) reached".formatted(agent.getMaxOpenPositions()), quote.ask(), null);
                    continue;
                }
                BigDecimal target = portfolio.equity().multiply(BigDecimal.valueOf(agent.getAllocationPct()))
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.DOWN);
                BigDecimal notional = target.min(cash.multiply(CASH_BUFFER)).setScale(2, RoundingMode.DOWN);
                if (notional.compareTo(MIN_ORDER_USD) < 0) {
                    record(agent, symbol, DecisionType.REJECTED, "Buy signal ignored: insufficient cash", quote.ask(), null);
                    continue;
                }
                TradeView t = send(agent, symbol, Side.BUY, null, notional, signal.reason(), DecisionType.BUY, quote.ask());
                if (t != null) {
                    owned++;
                    cash = cash.subtract(t.notional().add(t.fee()));
                    peakPrices.put(key(agent, symbol), quote.bid());
                }
            } else if (signal.action() == Action.SELL && mine) {
                TradeView t = send(agent, symbol, Side.SELL, pos.quantity(), null, signal.reason(), DecisionType.SELL, quote.bid());
                if (t != null) {
                    owned--;
                    cash = cash.add(t.notional().subtract(t.fee()));
                }
            }
        }
    }

    /** @return true when the position was closed */
    private boolean applyRiskExits(AgentDefinition agent, PositionView pos, Quote quote) {
        String k = key(agent, pos.symbol());
        double bid = quote.bid();
        double avg = pos.averagePrice().doubleValue();
        double pnlPct = (bid - avg) / avg * 100.0;
        double peak = peakPrices.merge(k, Math.max(bid, avg), Math::max);

        DecisionType type = null;
        String reason = null;
        if (agent.getStopLossPct() > 0 && pnlPct <= -agent.getStopLossPct()) {
            type = DecisionType.STOP_LOSS;
            reason = "Stop-loss hit: %.2f%% ≤ -%.2f%%".formatted(pnlPct, agent.getStopLossPct());
        } else if (agent.getTakeProfitPct() > 0 && pnlPct >= agent.getTakeProfitPct()) {
            type = DecisionType.TAKE_PROFIT;
            reason = "Take-profit hit: %.2f%% ≥ %.2f%%".formatted(pnlPct, agent.getTakeProfitPct());
        } else if (agent.getTrailingStopPct() > 0 && bid <= peak * (1 - agent.getTrailingStopPct() / 100.0) && bid > avg) {
            type = DecisionType.TRAILING_STOP;
            reason = "Trailing stop: %.4f is %.2f%% below peak %.4f".formatted(bid, (1 - bid / peak) * 100, peak);
        }
        if (type == null) {
            return false;
        }
        return send(agent, pos.symbol(), Side.SELL, pos.quantity(), null, reason, type, bid) != null;
    }

    private TradeView send(AgentDefinition agent, String symbol, Side side, BigDecimal qty, BigDecimal notional,
                           String reason, DecisionType type, double price) {
        try {
            TradeView t = gateway.placeOrder(agent.getAccountId(),
                    new OrderRequest(symbol, side, qty, notional, agent.getId(), agent.getName(), type.name() + ": " + reason));
            lastTradeAt.put(key(agent, symbol), Instant.now());
            if (side == Side.SELL) {
                peakPrices.remove(key(agent, symbol));
            }
            record(agent, symbol, type, reason, t.price().doubleValue(), t.id());
            return t;
        } catch (RuntimeException e) {
            record(agent, symbol, DecisionType.REJECTED, type.name() + " rejected: " + e.getMessage(), price, null);
            return null;
        }
    }

    private boolean inCooldown(AgentDefinition agent, String symbol) {
        Instant last = lastTradeAt.get(key(agent, symbol));
        return last != null && last.plusSeconds(agent.getCooldownSeconds()).isAfter(Instant.now());
    }

    // ------------------------------------------------------------------ observability

    void record(AgentDefinition agent, String symbol, DecisionType type, String reason, Double price, Long tradeId) {
        AgentDecision d = new AgentDecision(sequence.incrementAndGet(), agent.getId(), agent.getName(), symbol, type,
                reason, price, tradeId, Instant.now());
        Deque<AgentDecision> log = decisions.computeIfAbsent(agent.getId(), k -> new ArrayDeque<>());
        synchronized (log) {
            log.addFirst(d);
            while (log.size() > DECISION_LOG_SIZE) {
                log.removeLast();
            }
        }
        events.publishEvent(new AgentDecisionEvent(d));
    }

    private void monitor(AgentDefinition agent, String symbol, String signal, String reason, Map<String, Double> ind,
                         double price, boolean inPosition, int bars, int required) {
        monitors.computeIfAbsent(agent.getId(), k -> new ConcurrentHashMap<>())
                .put(symbol, new SymbolMonitor(symbol, signal, reason, ind, price, inPosition, bars, required, Instant.now()));
    }

    public List<AgentDecision> decisions(Long agentId, int limit) {
        Deque<AgentDecision> log = decisions.get(agentId);
        if (log == null) {
            return List.of();
        }
        synchronized (log) {
            return log.stream().limit(limit).toList();
        }
    }

    public List<AgentDecision> allDecisions(int limit) {
        return decisions.values().stream()
                .flatMap(d -> {
                    synchronized (d) {
                        return List.copyOf(d).stream();
                    }
                })
                .sorted((a, b) -> Long.compare(b.sequence(), a.sequence()))
                .limit(limit)
                .toList();
    }

    public List<SymbolMonitor> monitor(AgentDefinition agent) {
        Map<String, SymbolMonitor> m = monitors.getOrDefault(agent.getId(), Map.of());
        Map<String, SymbolMonitor> ordered = new LinkedHashMap<>();
        agent.getSymbols().forEach(s -> {
            if (m.containsKey(s)) {
                ordered.put(s, m.get(s));
            }
        });
        return List.copyOf(ordered.values());
    }

    void forget(Long agentId) {
        decisions.remove(agentId);
        monitors.remove(agentId);
    }

    private static String key(AgentDefinition agent, String symbol) {
        return agent.getId() + ":" + symbol;
    }
}
