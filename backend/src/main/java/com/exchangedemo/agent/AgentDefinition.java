package com.exchangedemo.agent;

import com.exchangedemo.agent.strategy.StrategyType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persistent configuration of an automated trading agent. */
@Entity
@Table(name = "agents")
public class AgentDefinition {

    public enum Status { RUNNING, STOPPED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private StrategyType strategy;

    @Column(nullable = false)
    private Long accountId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "agent_symbols", joinColumns = @JoinColumn(name = "agent_id"))
    @OrderColumn(name = "idx")
    @Column(name = "symbol", length = 20)
    private List<String> symbols = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "agent_params", joinColumns = @JoinColumn(name = "agent_id"))
    @MapKeyColumn(name = "param_key", length = 50)
    @Column(name = "param_value")
    private Map<String, Double> params = new HashMap<>();

    /** Percent of account equity committed to each new position. */
    private double allocationPct;
    /** Close when the position loses this percent (0 disables). */
    private double stopLossPct;
    /** Close when the position gains this percent (0 disables). */
    private double takeProfitPct;
    /** Close when price falls this percent from its high since entry (0 disables). */
    private double trailingStopPct;
    private int maxOpenPositions;
    /** Minimum seconds between two trades of this agent in the same symbol. */
    private int cooldownSeconds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.STOPPED;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public StrategyType getStrategy() { return strategy; }
    public void setStrategy(StrategyType strategy) { this.strategy = strategy; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public List<String> getSymbols() { return symbols; }
    public void setSymbols(List<String> symbols) { this.symbols = new ArrayList<>(symbols); }
    public Map<String, Double> getParams() { return params; }
    public void setParams(Map<String, Double> params) { this.params = new HashMap<>(params); }
    public double getAllocationPct() { return allocationPct; }
    public void setAllocationPct(double allocationPct) { this.allocationPct = allocationPct; }
    public double getStopLossPct() { return stopLossPct; }
    public void setStopLossPct(double stopLossPct) { this.stopLossPct = stopLossPct; }
    public double getTakeProfitPct() { return takeProfitPct; }
    public void setTakeProfitPct(double takeProfitPct) { this.takeProfitPct = takeProfitPct; }
    public double getTrailingStopPct() { return trailingStopPct; }
    public void setTrailingStopPct(double trailingStopPct) { this.trailingStopPct = trailingStopPct; }
    public int getMaxOpenPositions() { return maxOpenPositions; }
    public void setMaxOpenPositions(int maxOpenPositions) { this.maxOpenPositions = maxOpenPositions; }
    public int getCooldownSeconds() { return cooldownSeconds; }
    public void setCooldownSeconds(int cooldownSeconds) { this.cooldownSeconds = cooldownSeconds; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
}
