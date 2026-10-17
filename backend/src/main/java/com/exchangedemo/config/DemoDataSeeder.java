package com.exchangedemo.config;

import com.exchangedemo.account.AccountRepository;
import com.exchangedemo.account.AccountService;
import com.exchangedemo.agent.AgentDtos.AgentRequest;
import com.exchangedemo.agent.AgentService;
import com.exchangedemo.agent.strategy.StrategyType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Creates the demo account and a few example agents (stopped) on first start. */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final AccountRepository accounts;
    private final AccountService accountService;
    private final AgentService agentService;
    private final ExchangeProperties props;

    public DemoDataSeeder(AccountRepository accounts, AccountService accountService, AgentService agentService,
                          ExchangeProperties props) {
        this.accounts = accounts;
        this.accountService = accountService;
        this.agentService = agentService;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (accounts.count() > 0) {
            return;
        }
        Long id = accountService.create("Demo Account", props.account().baseCurrency(), props.account().initialCash()).getId();
        log.info("Created demo account {} with {} {}", id, props.account().initialCash(), props.account().baseCurrency());

        agentService.create(new AgentRequest("Trend Rider", StrategyType.SMA_CROSSOVER, id,
                List.of("BTC-USD", "ETH-USD", "SOL-USD"), Map.of(), 10, 3, 8, 2, 3, 60));
        agentService.create(new AgentRequest("Mean Reverter", StrategyType.RSI_REVERSION, id,
                List.of("AAPL", "MSFT", "NVDA", "SPY"), Map.of(), 8, 4, 5, 0, 3, 60));
        agentService.create(new AgentRequest("Breakout Hunter", StrategyType.DONCHIAN_BREAKOUT, id,
                List.of("QQQ", "TSLA", "BNB-USD", "XRP-USD"), Map.of(), 8, 3, 10, 2.5, 3, 120));
        agentService.create(new AgentRequest("FX Momentum", StrategyType.MACD_MOMENTUM, id,
                List.of("EURUSD", "GBPUSD", "JPYUSD", "HUFUSD"), Map.of(), 10, 1, 2, 0.5, 2, 60));
    }
}
