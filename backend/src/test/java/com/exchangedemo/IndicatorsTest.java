package com.exchangedemo;

import com.exchangedemo.agent.strategy.Indicators;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class IndicatorsTest {

    @Test
    void smaAveragesTheWindow() {
        double[] v = {1, 2, 3, 4, 5};
        assertThat(Indicators.sma(v, 3, 5)).isEqualTo(4.0);
        assertThat(Indicators.sma(v, 3, 4)).isEqualTo(3.0);
    }

    @Test
    void rsiIsHundredForStrictlyRisingSeries() {
        double[] v = new double[30];
        for (int i = 0; i < v.length; i++) v[i] = 100 + i;
        assertThat(Indicators.rsi(v, 14, v.length)).isEqualTo(100.0);
    }

    @Test
    void rsiIsNearFiftyForAlternatingSeries() {
        double[] v = new double[61];
        for (int i = 0; i < v.length; i++) v[i] = i % 2 == 0 ? 100 : 101;
        assertThat(Indicators.rsi(v, 14, v.length)).isCloseTo(50.0, within(5.0));
    }

    @Test
    void emaConvergesToConstant() {
        double[] v = new double[50];
        java.util.Arrays.fill(v, 7.0);
        double[] e = Indicators.ema(v, 10);
        assertThat(e[49]).isCloseTo(7.0, within(1e-9));
        assertThat(Double.isNaN(e[0])).isTrue();
    }
}
