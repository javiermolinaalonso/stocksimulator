package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.LogReturns;
import com.simulator.support.TestCandles;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

class ReturnSeriesTest {

  // Cocientes y logaritmos de precios de orden 100: el error de redondeo es ~1e-16.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  static final List<Candle> THREE_CANDLES =
      TestCandles.openCloseVolume(
          new double[][] {{100, 100, 1000}, {102, 110, 3000}, {99, 99, 500}});

  @Test
  void derives_the_daily_series() {
    ReturnSeries series = ReturnSeries.of(THREE_CANDLES);

    assertThat(series.size()).isEqualTo(2);
    assertThat(series.returns()).containsExactly(LogReturns.of(THREE_CANDLES));
    assertThat(series.returns())
        .containsExactly(new double[] {Math.log(110.0 / 100), Math.log(99.0 / 110)}, TOLERANCE);
    assertThat(series.absoluteReturns())
        .containsExactly(
            new double[] {Math.abs(Math.log(110.0 / 100)), Math.abs(Math.log(99.0 / 110))},
            TOLERANCE);
    // Gap = open_t / close_{t−1} − 1: 102/100 − 1 = 0,02 y 99/110 − 1 = −0,1.
    assertThat(series.gaps()).containsExactly(new double[] {0.02, -0.1}, TOLERANCE);
    // Decisión del usuario en #86: peor y mejor día en rendimiento simple, c_t / c_{t−1} − 1.
    assertThat(series.simpleReturns()).containsExactly(new double[] {0.1, -0.1}, TOLERANCE);
    // El volumen de la sesión t va con r_t: el de la primera vela se descarta.
    assertThat(series.volumes()).containsExactly(3000.0, 500.0);
  }

  @Test
  void single_candle_has_empty_series() {
    ReturnSeries series = ReturnSeries.of(TestCandles.closingAt(100));

    assertThat(series.size()).isZero();
    assertThat(series.returns()).isEmpty();
    assertThat(series.absoluteReturns()).isEmpty();
    assertThat(series.gaps()).isEmpty();
    assertThat(series.simpleReturns()).isEmpty();
    assertThat(series.volumes()).isEmpty();
  }

  @Test
  void exposes_copies() {
    ReturnSeries series = ReturnSeries.of(THREE_CANDLES);
    ReturnSeries reference = ReturnSeries.of(THREE_CANDLES);

    series.returns()[0] = 99;
    series.absoluteReturns()[0] = 99;
    series.gaps()[0] = 99;
    series.simpleReturns()[0] = 99;
    series.volumes()[0] = 99;

    assertThat(series.returns()).containsExactly(reference.returns());
    assertThat(series.absoluteReturns()).containsExactly(reference.absoluteReturns());
    assertThat(series.gaps()).containsExactly(reference.gaps());
    assertThat(series.simpleReturns()).containsExactly(reference.simpleReturns());
    assertThat(series.volumes()).containsExactly(reference.volumes());
  }
}
