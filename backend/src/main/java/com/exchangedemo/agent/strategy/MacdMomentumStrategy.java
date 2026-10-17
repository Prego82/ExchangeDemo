package com.exchangedemo.agent.strategy;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.exchangedemo.agent.strategy.Indicators.round;

/** Momentum: buy when the MACD histogram turns positive, sell when it turns negative. */
@Component
public class MacdMomentumStrategy implements TradingStrategy {

    @Override
    public StrategyType type() {
        return StrategyType.MACD_MOMENTUM;
    }

    @Override
    public String displayName() {
        return "MACD momentum";
    }

    @Override
    public String description() {
        return "Buys when the MACD line crosses above its signal line (histogram turns positive) and sells when it crosses back below.";
    }

    @Override
    public Map<String, Double> defaultParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("fastPeriod", 12.0);
        m.put("slowPeriod", 26.0);
        m.put("signalPeriod", 9.0);
        return m;
    }

    @Override
    public int requiredBars(Map<String, Double> p) {
        return p.get("slowPeriod").intValue() + p.get("signalPeriod").intValue() + 2;
    }

    @Override
    public Signal evaluate(Snapshot s, boolean inPosition, Map<String, Double> p) {
        int fast = p.get("fastPeriod").intValue();
        int slow = p.get("slowPeriod").intValue();
        int sig = p.get("signalPeriod").intValue();
        double[] c = s.closes();
        double[] emaFast = Indicators.ema(c, fast);
        double[] emaSlow = Indicators.ema(c, slow);
        // MACD line is defined from the point the slow EMA exists.
        double[] macd = new double[c.length - (slow - 1)];
        for (int i = slow - 1; i < c.length; i++) {
            macd[i - (slow - 1)] = emaFast[i] - emaSlow[i];
        }
        double[] signal = Indicators.ema(macd, sig);
        int n = macd.length;
        double histNow = macd[n - 1] - signal[n - 1];
        double histPrev = macd[n - 2] - signal[n - 2];
        Map<String, Double> ind = Map.of("macd", round(macd[n - 1], 6), "signal", round(signal[n - 1], 6),
                "histogram", round(histNow, 6));

        if (Double.isNaN(histNow) || Double.isNaN(histPrev)) {
            return Signal.hold("Warming up", ind);
        }
        if (!inPosition && histPrev <= 0 && histNow > 0) {
            return new Signal(Action.BUY, "Bullish MACD cross, histogram %.5f".formatted(histNow), ind);
        }
        if (inPosition && histNow < 0) {
            return new Signal(Action.SELL, "Bearish MACD, histogram %.5f".formatted(histNow), ind);
        }
        return Signal.hold(histNow > 0 ? "Positive momentum" : "Negative momentum", ind);
    }
}
