package com.exchangedemo.agent.strategy;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.exchangedemo.agent.strategy.Indicators.round;
import static com.exchangedemo.agent.strategy.Indicators.sma;

/** Trend following: enter when the fast SMA crosses above the slow SMA, exit when it falls back below. */
@Component
public class SmaCrossoverStrategy implements TradingStrategy {

    @Override
    public StrategyType type() {
        return StrategyType.SMA_CROSSOVER;
    }

    @Override
    public String displayName() {
        return "SMA crossover (trend following)";
    }

    @Override
    public String description() {
        return "Buys on a golden cross (fast SMA crosses above slow SMA) and sells when the fast SMA drops below the slow SMA.";
    }

    @Override
    public Map<String, Double> defaultParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("fastPeriod", 9.0);
        m.put("slowPeriod", 21.0);
        return m;
    }

    @Override
    public int requiredBars(Map<String, Double> p) {
        return p.get("slowPeriod").intValue() + 2;
    }

    @Override
    public Signal evaluate(Snapshot s, boolean inPosition, Map<String, Double> p) {
        int fast = p.get("fastPeriod").intValue();
        int slow = p.get("slowPeriod").intValue();
        double[] c = s.closes();
        int n = c.length;
        double fastNow = sma(c, fast, n), slowNow = sma(c, slow, n);
        double fastPrev = sma(c, fast, n - 1), slowPrev = sma(c, slow, n - 1);
        Map<String, Double> ind = Map.of("smaFast", round(fastNow, 6), "smaSlow", round(slowNow, 6));

        if (!inPosition && fastPrev <= slowPrev && fastNow > slowNow) {
            return new Signal(Action.BUY, "Golden cross: SMA%d %.4f crossed above SMA%d %.4f".formatted(fast, fastNow, slow, slowNow), ind);
        }
        if (inPosition && fastNow < slowNow) {
            return new Signal(Action.SELL, "Trend reversal: SMA%d %.4f below SMA%d %.4f".formatted(fast, fastNow, slow, slowNow), ind);
        }
        return Signal.hold(fastNow > slowNow ? "Uptrend, waiting for a fresh cross or exit" : "Downtrend, staying out", ind);
    }
}
