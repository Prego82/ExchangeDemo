package com.exchangedemo.market;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Thread-safe rolling series of fixed-interval candles built from price ticks. */
public class CandleSeries {

    private final long intervalMs;
    private final int maxSize;
    private final ArrayDeque<Candle> closed = new ArrayDeque<>();
    private Candle current;

    public CandleSeries(long intervalMs, int maxSize) {
        this.intervalMs = intervalMs;
        this.maxSize = maxSize;
    }

    public synchronized void add(double price, long timestampMs) {
        long bucket = timestampMs - (timestampMs % intervalMs);
        if (current == null) {
            current = new Candle(bucket, price, price, price, price);
        } else if (bucket > current.time()) {
            closed.addLast(current);
            while (closed.size() > maxSize) {
                closed.removeFirst();
            }
            current = new Candle(bucket, price, price, price, price);
        } else {
            current = current.with(price);
        }
    }

    /** Completed candles only — strategies use these so a signal cannot flicker within a bar. */
    public synchronized List<Candle> closedCandles() {
        return new ArrayList<>(closed);
    }

    /** Completed candles plus the bar in progress — used for charts. */
    public synchronized List<Candle> allCandles() {
        List<Candle> list = new ArrayList<>(closed);
        if (current != null) {
            list.add(current);
        }
        return list;
    }

    public synchronized void clear() {
        closed.clear();
        current = null;
    }
}
