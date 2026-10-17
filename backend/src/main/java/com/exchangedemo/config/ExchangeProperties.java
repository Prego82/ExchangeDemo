package com.exchangedemo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

@ConfigurationProperties(prefix = "exchange")
public record ExchangeProperties(Market market, Account account, Agents agents, Cors cors) {

    public enum Mode { SIMULATED, LIVE }

    public record Market(
            Mode mode,
            long tickMillis,
            int candleSeconds,
            int historySize,
            double simSpeed,
            String finnhubApiKey,
            String binanceBaseUrl,
            String frankfurterBaseUrl,
            String finnhubBaseUrl,
            long cryptoPollMillis,
            long stockPollMillis,
            long fxPollMillis) {
    }

    public record Account(BigDecimal initialCash, String baseCurrency) {
    }

    public record Agents(long evaluationMillis) {
    }

    public record Cors(List<String> allowedOrigins) {
    }
}
