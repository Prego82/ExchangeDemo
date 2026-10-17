package com.exchangedemo.agent;

import com.exchangedemo.account.AccountRepository;
import com.exchangedemo.account.Position;
import com.exchangedemo.account.PositionRepository;
import com.exchangedemo.account.Trade;
import com.exchangedemo.account.TradeRepository;
import com.exchangedemo.agent.AgentDtos.AgentDecision;
import com.exchangedemo.agent.AgentDtos.AgentRequest;
import com.exchangedemo.agent.AgentDtos.AgentStats;
import com.exchangedemo.agent.AgentDtos.AgentView;
import com.exchangedemo.agent.AgentDtos.DecisionType;
import com.exchangedemo.agent.AgentDtos.StrategyInfo;
import com.exchangedemo.agent.AgentDtos.SymbolMonitor;
import com.exchangedemo.agent.strategy.TradingStrategy;
import com.exchangedemo.market.InstrumentCatalog;
import com.exchangedemo.market.MarketDataService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

@Service
public class AgentService {

    private final AgentRepository agents;
    private final AgentEngine engine;
    private final AccountRepository accounts;
    private final PositionRepository positions;
    private final TradeRepository trades;
    private final InstrumentCatalog catalog;
    private final MarketDataService market;

    public AgentService(AgentRepository agents, AgentEngine engine, AccountRepository accounts,
                        PositionRepository positions, TradeRepository trades, InstrumentCatalog catalog,
                        MarketDataService market) {
        this.agents = agents;
        this.engine = engine;
        this.accounts = accounts;
        this.positions = positions;
        this.trades = trades;
        this.catalog = catalog;
        this.market = market;
    }

    public List<StrategyInfo> strategies() {
        return engine.strategies().stream()
                .map(s -> new StrategyInfo(s.type(), s.displayName(), s.description(), s.defaultParams()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AgentView> list() {
        return agents.findAll().stream()
                .sorted(Comparator.comparing(AgentDefinition::getId))
                .map(this::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public AgentView get(Long id) {
        return view(require(id));
    }

    @Transactional
    public AgentView create(AgentRequest req) {
        AgentDefinition a = new AgentDefinition();
        apply(a, req);
        return view(agents.save(a));
    }

    @Transactional
    public AgentView update(Long id, AgentRequest req) {
        AgentDefinition a = require(id);
        apply(a, req);
        return view(a);
    }

    @Transactional
    public void delete(Long id) {
        AgentDefinition a = require(id);
        if (a.getStatus() == AgentDefinition.Status.RUNNING) {
            throw new IllegalStateException("Stop the agent before deleting it");
        }
        // Positions it opened stay in the account and become manually managed.
        positions.findByOwnerAgentId(id).forEach(Position::releaseOwnership);
        agents.delete(a);
        engine.forget(id);
    }

    @Transactional
    public AgentView setRunning(Long id, boolean running) {
        AgentDefinition a = require(id);
        a.setStatus(running ? AgentDefinition.Status.RUNNING : AgentDefinition.Status.STOPPED);
        engine.record(a, null, running ? DecisionType.STARTED : DecisionType.STOPPED,
                running ? "Agent started" : "Agent stopped", null, null);
        return view(a);
    }

    public List<AgentDecision> decisions(Long id, int limit) {
        return engine.decisions(id, limit);
    }

    public List<AgentDecision> allDecisions(int limit) {
        return engine.allDecisions(limit);
    }

    @Transactional(readOnly = true)
    public List<SymbolMonitor> monitor(Long id) {
        return engine.monitor(require(id));
    }

    // ------------------------------------------------------------------ helpers

    private void apply(AgentDefinition a, AgentRequest req) {
        TradingStrategy strategy = engine.strategy(req.strategy());
        Long accountId = req.accountId() != null ? req.accountId()
                : accounts.findAll().stream().findFirst().orElseThrow(() -> new IllegalStateException("No account exists")).getId();
        if (!accounts.existsById(accountId)) {
            throw new IllegalArgumentException("Unknown account " + accountId);
        }
        List<String> symbols = new LinkedHashSet<>(req.symbols().stream()
                .map(s -> catalog.require(s.trim()).symbol())
                .toList()).stream().toList();
        a.setName(req.name().trim());
        a.setStrategy(req.strategy());
        a.setAccountId(accountId);
        a.setSymbols(symbols);
        a.setParams(strategy.resolve(req.params()));
        a.setAllocationPct(req.allocationPct());
        a.setStopLossPct(req.stopLossPct());
        a.setTakeProfitPct(req.takeProfitPct());
        a.setTrailingStopPct(req.trailingStopPct());
        a.setMaxOpenPositions(req.maxOpenPositions());
        a.setCooldownSeconds(req.cooldownSeconds());
    }

    private AgentDefinition require(Long id) {
        return agents.findById(id).orElseThrow(() -> new IllegalArgumentException("Unknown agent " + id));
    }

    private AgentView view(AgentDefinition a) {
        TradingStrategy strategy = engine.strategy(a.getStrategy());
        return new AgentView(a.getId(), a.getName(), a.getStrategy(), strategy.displayName(), a.getAccountId(),
                List.copyOf(a.getSymbols()), strategy.resolve(a.getParams()), a.getAllocationPct(), a.getStopLossPct(),
                a.getTakeProfitPct(), a.getTrailingStopPct(), a.getMaxOpenPositions(), a.getCooldownSeconds(),
                a.getStatus(), a.getCreatedAt(), stats(a.getId()));
    }

    private AgentStats stats(Long agentId) {
        List<Trade> history = trades.findByAgentId(agentId);
        List<Trade> closed = history.stream().filter(t -> t.getRealizedPnl() != null).toList();
        int wins = (int) closed.stream().filter(t -> t.getRealizedPnl().signum() > 0).count();
        BigDecimal realized = closed.stream().map(Trade::getRealizedPnl).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Position> open = positions.findByOwnerAgentId(agentId);
        BigDecimal unrealized = open.stream()
                .map(p -> BigDecimal.valueOf(market.requireQuote(p.getSymbol()).bid()).subtract(p.getAveragePrice())
                        .multiply(p.getQuantity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);
        double winRate = closed.isEmpty() ? 0 : wins * 100.0 / closed.size();
        return new AgentStats(history.size(), closed.size(), wins, winRate, realized.setScale(2, RoundingMode.HALF_EVEN),
                unrealized, open.size());
    }
}
