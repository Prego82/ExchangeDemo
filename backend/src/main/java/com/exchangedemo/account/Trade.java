package com.exchangedemo.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** An executed fill. Market orders fill immediately, so each accepted order produces exactly one trade. */
@Entity
@Table(name = "trades", indexes = {
        @Index(columnList = "account_id, executed_at"),
        @Index(columnList = "agent_id")
})
public class Trade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(nullable = false, length = 20)
    private String symbol;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4)
    private Side side;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal quantity;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal price;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal notional;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal fee;

    /** Realised P&L net of this trade's fee; null for opening trades. */
    @Column(precision = 24, scale = 8)
    private BigDecimal realizedPnl;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(length = 100)
    private String agentName;

    @Column(length = 500)
    private String reason;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    protected Trade() {
    }

    public Trade(Long accountId, String symbol, Side side, BigDecimal quantity, BigDecimal price, BigDecimal notional,
                 BigDecimal fee, BigDecimal realizedPnl, Long agentId, String agentName, String reason) {
        this.accountId = accountId;
        this.symbol = symbol;
        this.side = side;
        this.quantity = quantity;
        this.price = price;
        this.notional = notional;
        this.fee = fee;
        this.realizedPnl = realizedPnl;
        this.agentId = agentId;
        this.agentName = agentName;
        this.reason = reason;
        this.executedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public String getSymbol() { return symbol; }
    public Side getSide() { return side; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getNotional() { return notional; }
    public BigDecimal getFee() { return fee; }
    public BigDecimal getRealizedPnl() { return realizedPnl; }
    public Long getAgentId() { return agentId; }
    public String getAgentName() { return agentName; }
    public String getReason() { return reason; }
    public Instant getExecutedAt() { return executedAt; }
}
