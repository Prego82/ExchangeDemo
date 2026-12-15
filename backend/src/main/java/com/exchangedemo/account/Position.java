package com.exchangedemo.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An open long position. {@code ownerAgentId} is null for positions opened manually; agents only manage
 * (stop-loss, take-profit, exit signals) the positions they opened themselves.
 */
@Entity
@Table(name = "positions", uniqueConstraints = @UniqueConstraint(columnNames = {"account_id", "symbol"}))
public class Position {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "symbol", nullable = false, length = 20)
    private String symbol;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal quantity;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal averagePrice;

    @Column(name = "owner_agent_id")
    private Long ownerAgentId;

    @Column(nullable = false)
    private Instant openedAt;

    protected Position() {
    }

    public Position(Long accountId, String symbol, BigDecimal quantity, BigDecimal averagePrice, Long ownerAgentId) {
        this.accountId = accountId;
        this.symbol = symbol;
        this.quantity = quantity;
        this.averagePrice = averagePrice;
        this.ownerAgentId = ownerAgentId;
        this.openedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public String getSymbol() { return symbol; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getAveragePrice() { return averagePrice; }
    public Long getOwnerAgentId() { return ownerAgentId; }
    public Instant getOpenedAt() { return openedAt; }

    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public void setAveragePrice(BigDecimal averagePrice) { this.averagePrice = averagePrice; }

    /** Hands the position back to manual management (used when its agent is deleted). */
    public void releaseOwnership() { this.ownerAgentId = null; }
}
