package com.exchangedemo.account;

import com.exchangedemo.market.AssetClass;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** API/port data types for the account bounded context. */
public final class Dtos {

    private Dtos() {
    }

    /**
     * Order sent through the {@link TradingGateway}. Exactly one of quantity or notional (USD amount) is used;
     * quantity wins when both are set. Agent fields are null for manual orders.
     */
    public record OrderRequest(String symbol, Side side, BigDecimal quantity, BigDecimal notional,
                               Long agentId, String agentName, String reason) {

        public static OrderRequest manual(String symbol, Side side, BigDecimal quantity, BigDecimal notional) {
            return new OrderRequest(symbol, side, quantity, notional, null, null, "Manual order");
        }
    }

    /** Body of POST /api/accounts/{id}/orders. */
    public record ManualOrder(@NotBlank String symbol, @NotNull Side side,
                              @Positive BigDecimal quantity, @Positive BigDecimal notional) {
    }

    public record TradeView(Long id, Long accountId, String symbol, Side side, BigDecimal quantity, BigDecimal price,
                            BigDecimal notional, BigDecimal fee, BigDecimal realizedPnl, Long agentId,
                            String agentName, String reason, Instant executedAt) {

        static TradeView of(Trade t) {
            return new TradeView(t.getId(), t.getAccountId(), t.getSymbol(), t.getSide(), t.getQuantity(),
                    t.getPrice(), t.getNotional(), t.getFee(), t.getRealizedPnl(), t.getAgentId(),
                    t.getAgentName(), t.getReason(), t.getExecutedAt());
        }
    }

    public record PositionView(String symbol, String name, AssetClass assetClass, BigDecimal quantity,
                               BigDecimal averagePrice, BigDecimal lastPrice, BigDecimal costBasis,
                               BigDecimal marketValue, BigDecimal unrealizedPnl, BigDecimal unrealizedPnlPct,
                               Long ownerAgentId, Instant openedAt) {
    }

    public record PortfolioView(Long accountId, String name, String currency, BigDecimal cash,
                                BigDecimal positionsValue, BigDecimal equity, BigDecimal initialCash,
                                BigDecimal realizedPnl, BigDecimal unrealizedPnl, BigDecimal totalPnl,
                                BigDecimal totalPnlPct, BigDecimal fees, List<PositionView> positions,
                                Instant valuedAt) {
    }

    public record AccountSummary(Long id, String name, String currency, BigDecimal cash, BigDecimal initialCash,
                                 Instant createdAt) {
    }

    /** Published after a trade is committed; the stream layer forwards it to browsers. */
    public record TradeExecutedEvent(TradeView trade) {
    }

    public record AccountResetEvent(Long accountId) {
    }
}
