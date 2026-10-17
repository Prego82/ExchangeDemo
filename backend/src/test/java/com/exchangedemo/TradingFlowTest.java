package com.exchangedemo;

import com.exchangedemo.account.AccountService;
import com.exchangedemo.account.Dtos.OrderRequest;
import com.exchangedemo.account.Dtos.PortfolioView;
import com.exchangedemo.account.Dtos.TradeView;
import com.exchangedemo.account.Side;
import com.exchangedemo.agent.AgentDtos.AgentView;
import com.exchangedemo.agent.AgentEngine;
import com.exchangedemo.agent.AgentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "exchange.market.mode=SIMULATED",
        "spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1"
})
class TradingFlowTest {

    @Autowired AccountService accounts;
    @Autowired AgentService agents;
    @Autowired AgentEngine engine;

    long accountId;

    @BeforeEach
    void setUp() {
        accountId = accounts.accounts().getFirst().id();
        agents.list().forEach(a -> agents.setRunning(a.id(), false));
        accounts.reset(accountId);
    }

    @Test
    void buyThenSellUpdatesCashPositionsAndPnl() {
        TradeView buy = accounts.placeOrder(accountId,
                OrderRequest.manual("AAPL", Side.BUY, null, new BigDecimal("10000")));
        assertThat(buy.quantity()).isPositive();

        PortfolioView afterBuy = accounts.portfolio(accountId);
        assertThat(afterBuy.positions()).hasSize(1);
        assertThat(afterBuy.cash()).isLessThan(new BigDecimal("90001"));

        TradeView sell = accounts.placeOrder(accountId,
                OrderRequest.manual("AAPL", Side.SELL, buy.quantity(), null));
        assertThat(sell.realizedPnl()).isNotNull();

        PortfolioView afterSell = accounts.portfolio(accountId);
        assertThat(afterSell.positions()).isEmpty();
        // Round trip costs spread + 2 commissions, so equity is a little below the start.
        assertThat(afterSell.equity()).isLessThan(afterSell.initialCash());
        assertThat(afterSell.equity()).isGreaterThan(new BigDecimal("99900"));
    }

    @Test
    void rejectsOverspendingAndShortSelling() {
        assertThatThrownBy(() -> accounts.placeOrder(accountId,
                OrderRequest.manual("BTC-USD", Side.BUY, null, new BigDecimal("1000000"))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Insufficient cash");
        assertThatThrownBy(() -> accounts.placeOrder(accountId,
                OrderRequest.manual("ETH-USD", Side.SELL, BigDecimal.ONE, null)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("short selling");
    }

    @Test
    void seededAgentsCanRunACycle() {
        List<AgentView> seeded = agents.list();
        assertThat(seeded).hasSizeGreaterThanOrEqualTo(4);
        seeded.forEach(a -> agents.setRunning(a.id(), true));
        engine.runCycle();
        // Simulated history is back-filled, so every watched symbol has been evaluated.
        seeded.forEach(a -> assertThat(agents.monitor(a.id())).hasSize(a.symbols().size()));
        seeded.forEach(a -> agents.setRunning(a.id(), false));
    }
}
