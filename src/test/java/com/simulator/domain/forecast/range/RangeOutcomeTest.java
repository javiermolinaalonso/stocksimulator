package com.simulator.domain.forecast.range;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.forecast.HorizonForecast;
import com.simulator.domain.forecast.PriceDistribution;
import com.simulator.domain.forecast.PriceInterval;
import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.RealizedStatistics;
import com.simulator.support.TestCandles;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RangeOutcomeTest {

  // Solo absorbe el redondeo de la interpolación de percentiles y de la división por el cierre.
  private static final double ROUNDING = 1e-12;

  private static final double CUT_CLOSE = 50;
  private static final int HISTORY = 21;
  private static final RangeIntervals INTERVALS = new RangeIntervals(50, 90);

  // Precios 1, 2, …, 101: banda del 50 % = [26, 76] y del 90 % = [6, 96].
  private static final PriceDistribution DISTRIBUTION =
      PriceDistribution.of(IntStream.rangeClosed(1, 101).asDoubleStream().toArray());
  private static final PriceInterval INNER = DISTRIBUTION.interval(50);
  private static final PriceInterval OUTER = DISTRIBUTION.interval(90);

  // Filas {open, high, low, close}.
  private static double[] bar(double high, double low, double close) {
    return new double[] {close, high, low, close};
  }

  private static double[] flatBar(double price) {
    return bar(price, price, price);
  }

  // Cierres alternos y crecientes para que la volatilidad no sea cero; el último es el del corte.
  private static double[][] historyRows(int size) {
    double[][] rows = new double[size][];
    for (int i = 0; i < size; i++) {
      int age = size - 1 - i;
      rows[i] = flatBar(CUT_CLOSE + (age % 2) * (1 + 0.1 * age));
    }
    return rows;
  }

  private static HorizonForecast forecast(double[][] history, double[]... future) {
    double[][] rows = Arrays.copyOf(history, history.length + future.length);
    System.arraycopy(future, 0, rows, history.length, future.length);
    List<Candle> candles = TestCandles.ohlc(rows);
    return new HorizonForecast(
        candles.subList(0, history.length),
        DISTRIBUTION,
        candles.subList(history.length, candles.size()));
  }

  private static RangeOutcome outcome(double[]... future) {
    return RangeOutcome.of(forecast(historyRows(HISTORY), future), INTERVALS);
  }

  private static RangeOutcome endingAt(double finalClose) {
    return outcome(flatBar(finalClose));
  }

  @Test
  void records_what_was_known_at_the_cut_and_what_happened_until_expiry() {
    HorizonForecast forecast =
        forecast(historyRows(HISTORY), bar(60, 40, 55), bar(80, 45, 70), bar(72, 30, 65));

    RangeOutcome outcome = RangeOutcome.of(forecast, INTERVALS);

    assertThat(outcome.cutIndex()).isEqualTo(HISTORY - 1);
    assertThat(outcome.cutDate()).isEqualTo(forecast.cut().date());
    assertThat(outcome.expiryDate()).isEqualTo(forecast.expiry().date());
    assertThat(outcome.cutClose()).isEqualTo(CUT_CLOSE);
    assertThat(outcome.inner()).isEqualTo(INNER);
    assertThat(outcome.outer()).isEqualTo(OUTER);
    assertThat(outcome.finalClose()).isEqualTo(65);
    assertThat(outcome.lowest()).isEqualTo(30);
    assertThat(outcome.highest()).isEqualTo(80);
  }

  @ParameterizedTest
  @CsvSource({"50, INSIDE_INNER", "80, OUTER_ONLY", "10, OUTER_ONLY", "5, BELOW", "97, ABOVE"})
  void classifies_the_final_close(double finalClose, RangePosition expected) {
    assertThat(endingAt(finalClose).position()).isEqualTo(expected);
  }

  @Test
  void a_close_on_the_edge_is_inside() {
    assertThat(endingAt(INNER.lower()).position()).isEqualTo(RangePosition.INSIDE_INNER);
    assertThat(endingAt(INNER.upper()).position()).isEqualTo(RangePosition.INSIDE_INNER);
    assertThat(endingAt(OUTER.lower()).position()).isEqualTo(RangePosition.OUTER_ONLY);
    assertThat(endingAt(OUTER.upper()).position()).isEqualTo(RangePosition.OUTER_ONLY);
  }

  @ParameterizedTest
  @CsvSource({"5, 0.02", "98, 0.04", "50, 0.0", "80, 0.0", "10, 0.0"})
  void miss_is_the_distance_to_the_outer_edge_over_the_cut_close(
      double finalClose, double expected) {
    assertThat(endingAt(finalClose).missSize()).isCloseTo(expected, within(ROUNDING));
  }

  @ParameterizedTest
  @CsvSource({
    "60, 5, true, false",
    "97, 40, false, true",
    "97, 5, true, true",
    "90, 10, false, false"
  })
  void touch_uses_highs_and_lows_until_expiry(
      double high, double low, boolean below, boolean above) {
    RangeOutcome outcome = outcome(flatBar(50), bar(high, low, 50), flatBar(50));

    assertThat(outcome.position()).isEqualTo(RangePosition.INSIDE_INNER);
    assertThat(outcome.touchedBelow()).isEqualTo(below);
    assertThat(outcome.touchedAbove()).isEqualTo(above);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 2})
  void the_first_session_and_the_expiry_session_count_as_touches(int session) {
    double[][] future = {flatBar(50), flatBar(50), flatBar(50)};
    future[session] = bar(97, 5, 50);

    RangeOutcome outcome = outcome(future);

    assertThat(outcome.touchedBelow()).isTrue();
    assertThat(outcome.touchedAbove()).isTrue();
  }

  @Test
  void a_low_or_high_exactly_on_the_edge_does_not_touch() {
    RangeOutcome outcome = outcome(bar(OUTER.upper(), OUTER.lower(), 50));

    assertThat(outcome.touchedBelow()).isFalse();
    assertThat(outcome.touchedAbove()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(doubles = {1, 5, 5.999})
  void a_miss_below_is_always_a_touch_below(double finalClose) {
    RangeOutcome outcome = outcome(flatBar(50), flatBar(finalClose));

    assertThat(outcome.position()).isEqualTo(RangePosition.BELOW);
    assertThat(outcome.touchedBelow()).isTrue();
    assertThat(outcome.touchedAbove()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(doubles = {96.001, 97, 150})
  void a_miss_above_is_always_a_touch_above(double finalClose) {
    RangeOutcome outcome = outcome(flatBar(50), flatBar(finalClose));

    assertThat(outcome.position()).isEqualTo(RangePosition.ABOVE);
    assertThat(outcome.touchedAbove()).isTrue();
    assertThat(outcome.touchedBelow()).isFalse();
  }

  @Test
  void the_cut_candle_does_not_count_as_a_touch() {
    double[][] history = historyRows(HISTORY);
    history[HISTORY - 1] = bar(500, 1, CUT_CLOSE);

    RangeOutcome outcome = RangeOutcome.of(forecast(history, bar(60, 40, 50)), INTERVALS);

    assertThat(outcome.touchedBelow()).isFalse();
    assertThat(outcome.touchedAbove()).isFalse();
    assertThat(outcome.lowest()).isEqualTo(40);
    assertThat(outcome.highest()).isEqualTo(60);
  }

  @Test
  void recent_volatility_uses_the_last_20_returns() {
    int size = 30;
    int oldestUsed = size - HISTORY;
    double[][] history = historyRows(size);
    HorizonForecast forecast = forecast(history, flatBar(50));
    double expected =
        RealizedStatistics.annualizedVolatility(forecast.history().subList(oldestUsed, size))
            .orElseThrow();

    double volatility = RangeOutcome.of(forecast, INTERVALS).recentVolatility();

    assertThat(volatility).isPositive().isCloseTo(expected, within(ROUNDING));

    double[][] changedBefore = history.clone();
    changedBefore[oldestUsed - 1] = flatBar(500);
    assertThat(RangeOutcome.of(forecast(changedBefore, flatBar(50)), INTERVALS).recentVolatility())
        .isEqualTo(volatility);

    double[][] changedInside = history.clone();
    changedInside[oldestUsed] = flatBar(500);
    assertThat(RangeOutcome.of(forecast(changedInside, flatBar(50)), INTERVALS).recentVolatility())
        .isNotEqualTo(volatility);
  }

  @Test
  void rejects_a_history_shorter_than_21_candles() {
    HorizonForecast forecast = forecast(historyRows(HISTORY - 1), flatBar(50));

    assertThatIllegalArgumentException().isThrownBy(() -> RangeOutcome.of(forecast, INTERVALS));
  }
}
