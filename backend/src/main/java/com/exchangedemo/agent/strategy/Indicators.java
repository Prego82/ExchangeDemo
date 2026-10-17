package com.exchangedemo.agent.strategy;

/** Technical-analysis helpers. All "end" indexes are exclusive. */
public final class Indicators {

    private Indicators() {
    }

    /** Simple moving average of values[end-period, end). */
    public static double sma(double[] values, int period, int end) {
        if (period <= 0 || end < period || end > values.length) {
            throw new IllegalArgumentException("Not enough data for SMA(" + period + ")");
        }
        double sum = 0;
        for (int i = end - period; i < end; i++) {
            sum += values[i];
        }
        return sum / period;
    }

    /** Exponential moving average series seeded with the SMA of the first {@code period} values. */
    public static double[] ema(double[] values, int period) {
        double[] out = new double[values.length];
        if (values.length < period) {
            return out;
        }
        double k = 2.0 / (period + 1);
        double prev = sma(values, period, period);
        for (int i = 0; i < values.length; i++) {
            if (i < period - 1) {
                out[i] = Double.NaN;
            } else if (i == period - 1) {
                out[i] = prev;
            } else {
                prev = values[i] * k + prev * (1 - k);
                out[i] = prev;
            }
        }
        return out;
    }

    /** Wilder's RSI computed over values[0, end). */
    public static double rsi(double[] values, int period, int end) {
        if (end <= period || end > values.length) {
            throw new IllegalArgumentException("Not enough data for RSI(" + period + ")");
        }
        double gain = 0, loss = 0;
        for (int i = 1; i <= period; i++) {
            double d = values[i] - values[i - 1];
            if (d >= 0) gain += d; else loss -= d;
        }
        double avgGain = gain / period, avgLoss = loss / period;
        for (int i = period + 1; i < end; i++) {
            double d = values[i] - values[i - 1];
            avgGain = (avgGain * (period - 1) + Math.max(d, 0)) / period;
            avgLoss = (avgLoss * (period - 1) + Math.max(-d, 0)) / period;
        }
        if (avgLoss == 0) {
            return avgGain == 0 ? 50 : 100;
        }
        double rs = avgGain / avgLoss;
        return 100 - 100 / (1 + rs);
    }

    public static double highest(double[] values, int from, int to) {
        double max = Double.NEGATIVE_INFINITY;
        for (int i = Math.max(0, from); i < to; i++) {
            max = Math.max(max, values[i]);
        }
        return max;
    }

    public static double lowest(double[] values, int from, int to) {
        double min = Double.POSITIVE_INFINITY;
        for (int i = Math.max(0, from); i < to; i++) {
            min = Math.min(min, values[i]);
        }
        return min;
    }

    public static double round(double v, int decimals) {
        double f = Math.pow(10, decimals);
        return Math.round(v * f) / f;
    }
}
