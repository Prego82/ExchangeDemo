package com.exchangedemo.agent;

import com.exchangedemo.agent.strategy.StrategyType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AgentDtos {

    private AgentDtos() {
    }

    public enum DecisionType { BUY, SELL, STOP_LOSS, TAKE_PROFIT, TRAILING_STOP, REJECTED, ERROR, STARTED, STOPPED }

    /** Create / update payload. */
    public record AgentRequest(
            @NotBlank String name,
            @NotNull StrategyType strategy,
            Long accountId,
            @NotEmpty List<String> symbols,
            Map<String, Double> params,
            @DecimalMin("0.5") @DecimalMax("100") double allocationPct,
            @DecimalMin("0") @DecimalMax("100") double stopLossPct,
            @DecimalMin("0") @DecimalMax("1000") double takeProfitPct,
            @DecimalMin("0") @DecimalMax("100") double trailingStopPct,
            @Min(1) @Max(50) int maxOpenPositions,
            @Min(0) @Max(86400) int cooldownSeconds) {
    }

    public record AgentView(
            Long id, String name, StrategyType strategy, String strategyName, Long accountId, List<String> symbols,
            Map<String, Double> params, double allocationPct, double stopLossPct, double takeProfitPct,
            double trailingStopPct, int maxOpenPositions, int cooldownSeconds, AgentDefinition.Status status,
            Instant createdAt, AgentStats stats) {
    }

    public record AgentStats(int trades, int closedTrades, int winningTrades, double winRatePct,
                             BigDecimal realizedPnl, BigDecimal unrealizedPnl, int openPositions) {
    }

    /** Something the agent did (or tried to do). Kept in memory; executed trades are also persisted. */
    public record AgentDecision(long sequence, Long agentId, String agentName, String symbol, DecisionType type,
                                String reason, Double price, Long tradeId, Instant time) {
    }

    /** Latest evaluation of one instrument by one agent — the agent's "view of the market". */
    public record SymbolMonitor(String symbol, String signal, String reason, Map<String, Double> indicators,
                                double price, boolean inPosition, int bars, int requiredBars, Instant evaluatedAt) {
    }

    public record StrategyInfo(StrategyType type, String name, String description, Map<String, Double> defaultParams) {
    }

    public record AgentDecisionEvent(AgentDecision decision) {
    }
}
