package com.exchangedemo.agent.strategy;

import com.exchangedemo.market.Quote;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A stateless entry/exit rule set. Strategies only decide; position sizing, risk exits (stop-loss,
 * take-profit, trailing stop), cooldowns and order placement belong to the agent engine.
 */
public interface TradingStrategy {

    StrategyType type();

    String displayName();

    String description();

    /** Tunable parameters with their default values. */
    Map<String, Double> defaultParams();

    /** Number of completed candles needed before {@link #evaluate} can run. */
    int requiredBars(Map<String, Double> params);

    Signal evaluate(Snapshot snapshot, boolean inPosition, Map<String, Double> params);

    enum Action { BUY, SELL, HOLD }

    /** Completed-candle history plus the live quote of one instrument. */
    record Snapshot(String symbol, Quote quote, double[] closes, double[] highs, double[] lows) {
        public int size() {
            return closes.length;
        }
    }

    record Signal(Action action, String reason, Map<String, Double> indicators) {
        public static Signal hold(String reason, Map<String, Double> indicators) {
            return new Signal(Action.HOLD, reason, indicators);
        }
    }

    /** Defaults overlaid with the agent's configured values. */
    default Map<String, Double> resolve(Map<String, Double> configured) {
        Map<String, Double> p = new LinkedHashMap<>(defaultParams());
        if (configured != null) {
            configured.forEach((k, v) -> {
                if (p.containsKey(k) && v != null) {
                    p.put(k, v);
                }
            });
        }
        return p;
    }
}
