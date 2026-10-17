package com.exchangedemo.market;

/** OHLC bar. {@code time} is the bar's start in epoch milliseconds. */
public record Candle(long time, double open, double high, double low, double close) {

    Candle with(double price) {
        return new Candle(time, open, Math.max(high, price), Math.min(low, price), price);
    }
}
