package com.exchangedemo.agent.strategy;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.exchangedemo.agent.strategy.Indicators.round;

/** Mean reversion: buy oversold, sell once RSI recovers to the exit level. */
@Component
public class RsiReversionStrategy implements TradingStrategy {

    @Override
    public StrategyType type() {
        return StrategyType.RSI_REVERSION;
    }

    @Override
    public String displayName() {
        return "RSI mean reversion";
    }

    @Override
    public String description() {
        return "Buys when RSI drops below the oversold level and sells when RSI recovers above the exit level.";
    }

    @Override
    public Map<String, Double> defaultParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("period", 14.0);
        m.put("oversold", 30.0);
        m.put("exitLevel", 60.0);
        return m;
    }

    @Override
    public int requiredBars(Map<String, Double> p) {
        return p.get("period").intValue() * 2 + 1;
    }

    @Override
    public Signal evaluate(Snapshot s, boolean inPosition, Map<String, Double> p) {
        int period = p.get("period").intValue();
        double oversold = p.get("oversold");
        double exit = p.get("exitLevel");
        double rsi = Indicators.rsi(s.closes(), period, s.size());
        Map<String, Double> ind = Map.of("rsi", round(rsi, 2));

        if (!inPosition && rsi < oversold) {
            return new Signal(Action.BUY, "Oversold: RSI(%d) %.1f < %.0f".formatted(period, rsi, oversold), ind);
        }
        if (inPosition && rsi > exit) {
            return new Signal(Action.SELL, "Reverted: RSI(%d) %.1f > %.0f".formatted(period, rsi, exit), ind);
        }
        return Signal.hold("RSI(%d) %.1f".formatted(period, rsi), ind);
    }
}
