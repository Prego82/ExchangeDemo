package com.exchangedemo.agent.strategy;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.exchangedemo.agent.strategy.Indicators.highest;
import static com.exchangedemo.agent.strategy.Indicators.lowest;
import static com.exchangedemo.agent.strategy.Indicators.round;

/** Turtle-style channel breakout: buy a new N-bar high, sell a new M-bar low. */
@Component
public class DonchianBreakoutStrategy implements TradingStrategy {

    @Override
    public StrategyType type() {
        return StrategyType.DONCHIAN_BREAKOUT;
    }

    @Override
    public String displayName() {
        return "Donchian channel breakout";
    }

    @Override
    public String description() {
        return "Buys when the close breaks above the highest high of the entry window and sells when it breaks below the lowest low of the exit window.";
    }

    @Override
    public Map<String, Double> defaultParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("entryPeriod", 20.0);
        m.put("exitPeriod", 10.0);
        return m;
    }

    @Override
    public int requiredBars(Map<String, Double> p) {
        return Math.max(p.get("entryPeriod").intValue(), p.get("exitPeriod").intValue()) + 2;
    }

    @Override
    public Signal evaluate(Snapshot s, boolean inPosition, Map<String, Double> p) {
        int entry = p.get("entryPeriod").intValue();
        int exit = p.get("exitPeriod").intValue();
        int n = s.size();
        double close = s.closes()[n - 1];
        // Channels exclude the latest bar so the breakout is measured against prior range.
        double upper = highest(s.highs(), n - 1 - entry, n - 1);
        double lower = lowest(s.lows(), n - 1 - exit, n - 1);
        Map<String, Double> ind = Map.of("upper", round(upper, 6), "lower", round(lower, 6), "close", round(close, 6));

        if (!inPosition && close > upper) {
            return new Signal(Action.BUY, "Breakout: close %.4f > %d-bar high %.4f".formatted(close, entry, upper), ind);
        }
        if (inPosition && close < lower) {
            return new Signal(Action.SELL, "Breakdown: close %.4f < %d-bar low %.4f".formatted(close, exit, lower), ind);
        }
        return Signal.hold("Inside channel %.4f – %.4f".formatted(lower, upper), ind);
    }
}
