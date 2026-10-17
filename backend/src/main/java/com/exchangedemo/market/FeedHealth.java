package com.exchangedemo.market;

import java.time.Instant;

/** Health snapshot of a market-data feed, exposed to the UI. */
public record FeedHealth(String feed, boolean healthy, int consecutiveFailures, Instant lastSuccess, String lastError) {
}
