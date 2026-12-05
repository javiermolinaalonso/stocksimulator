package com.simulator.service.indicators;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.indicator.MovingAverageCalculator;
import com.simulator.domain.indicator.MovingAverageType;
import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class Ta4jMovingAverageCalculatorTest {

  // 1e-9 relativo (feature #1) = 1e-7 %.
  private static final double REL_PERCENT = 1e-7;

  private static final double[] CLOSES = {2, 4, 6, 8, 4, 2};

  private final MovingAverageCalculator calculator = new Ta4jMovingAverageCalculator();

  @Test
  void sma_is_arithmetic_mean_of_last_n_closes() {
    List<Double> sma = calculator.movingAverage(candles(), MovingAverageType.SMA, 3);

    assertValues(sma, null, null, 4.0, 6.0, 6.0, 14.0 / 3.0);
  }

  // La EMA por defecto de TA4j se siembra con el primer cierre y daría 4.5 en el índice 2.
  @Test
  void ema_is_seeded_with_sma_of_first_n_closes() {
    List<Double> ema = calculator.movingAverage(candles(), MovingAverageType.EMA, 3);

    assertValues(ema, null, null, 4.0, 6.0, 5.0, 3.5);
  }

  @Test
  void ema_uses_alpha_two_over_n_plus_one() {
    List<Double> ema = calculator.movingAverage(candles(), MovingAverageType.EMA, 2);

    assertValues(ema, null, 3.0, 5.0, 7.0, 5.0, 3.0);
  }

  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void window_of_one_returns_closes(MovingAverageType type) {
    List<Double> values = calculator.movingAverage(candles(), type, 1);

    assertValues(values, 2.0, 4.0, 6.0, 8.0, 4.0, 2.0);
  }

  // Con ventana = nº de velas la EMA solo tiene su semilla, que es la SMA(n).
  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void window_equal_to_size_defines_only_last_value(MovingAverageType type) {
    List<Double> values = calculator.movingAverage(candles(), type, CLOSES.length);

    assertValues(values, null, null, null, null, null, 26.0 / 6.0);
  }

  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void window_larger_than_series_is_all_null(MovingAverageType type) {
    List<Double> values = calculator.movingAverage(candles(), type, CLOSES.length + 1);

    assertThat(values).hasSize(CLOSES.length).containsOnlyNulls();
  }

  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void result_has_same_length_as_candles(MovingAverageType type) {
    List<Candle> candles = TestCandles.flat(40, 100.0);

    assertThat(calculator.movingAverage(candles, type, 7)).hasSize(candles.size());
  }

  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void empty_candles_give_empty_list(MovingAverageType type) {
    assertThat(calculator.movingAverage(List.of(), type, 3)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejects_non_positive_window(int window) {
    for (MovingAverageType type : MovingAverageType.values()) {
      assertThatThrownBy(() -> calculator.movingAverage(candles(), type, window))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void is_deterministic(MovingAverageType type) {
    List<Double> first = calculator.movingAverage(candles(), type, 3);
    List<Double> second = new Ta4jMovingAverageCalculator().movingAverage(candles(), type, 3);

    assertThat(second).isEqualTo(first);
  }

  // La apertura alterna por encima y por debajo del cierre para que ni el máximo ni el mínimo
  // coincidan siempre con él: solo una media sobre el cierre da los valores esperados.
  private static List<Candle> candles() {
    double[][] openClose = new double[CLOSES.length][];
    for (int i = 0; i < CLOSES.length; i++) {
      double open = i % 2 == 0 ? CLOSES[i] + 1 : CLOSES[i] - 1;
      openClose[i] = new double[] {open, CLOSES[i]};
    }
    return TestCandles.of(openClose);
  }

  private static void assertValues(List<Double> actual, Double... expected) {
    assertThat(actual).hasSize(expected.length);
    for (int i = 0; i < expected.length; i++) {
      if (expected[i] == null) {
        assertThat(actual.get(i)).as("index %d", i).isNull();
      } else {
        assertThat(actual.get(i))
            .as("index %d", i)
            .isCloseTo(expected[i], withinPercentage(REL_PERCENT));
      }
    }
  }
}
