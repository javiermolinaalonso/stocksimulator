package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CandleTest {

  private static final LocalDate DATE = LocalDate.of(2026, 1, 2);

  @Test
  void keeps_consistent_values() {
    Candle candle = new Candle(DATE, 100.0, 105.0, 95.0, 102.0, 1_000L);

    assertThat(candle.date()).isEqualTo(DATE);
    assertThat(candle.open()).isEqualTo(100.0);
    assertThat(candle.high()).isEqualTo(105.0);
    assertThat(candle.low()).isEqualTo(95.0);
    assertThat(candle.close()).isEqualTo(102.0);
    assertThat(candle.volume()).isEqualTo(1_000L);
  }

  @Test
  void accepts_open_equal_to_close() {
    Candle candle = new Candle(DATE, 100.0, 100.0, 100.0, 100.0, 0L);

    assertThat(candle.high()).isEqualTo(candle.low());
  }

  @Test
  void rejects_null_date() {
    assertThatThrownBy(() -> new Candle(null, 100.0, 105.0, 95.0, 102.0, 1L))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("date");
  }

  @ParameterizedTest
  @MethodSource("invalidPrices")
  void rejects_non_finite_or_non_positive_prices(
      double open, double high, double low, double close) {
    assertThatThrownBy(() -> new Candle(DATE, open, high, low, close, 1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("prices");
  }

  static Stream<Arguments> invalidPrices() {
    return Stream.of(
        arguments(Double.NaN, 105.0, 95.0, 102.0),
        arguments(100.0, Double.POSITIVE_INFINITY, 95.0, 102.0),
        arguments(100.0, 105.0, Double.NEGATIVE_INFINITY, 102.0),
        arguments(100.0, 105.0, 95.0, 0.0),
        arguments(-1.0, 105.0, 95.0, 102.0));
  }

  @Test
  void rejects_low_above_open_and_close() {
    assertThatThrownBy(() -> new Candle(DATE, 100.0, 105.0, 101.0, 102.0, 1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("OHLC");
  }

  @Test
  void rejects_high_below_open_and_close() {
    assertThatThrownBy(() -> new Candle(DATE, 100.0, 101.0, 95.0, 102.0, 1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("OHLC");
  }

  @Test
  void rejects_negative_volume() {
    assertThatThrownBy(() -> new Candle(DATE, 100.0, 105.0, 95.0, 102.0, -1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("volume");
  }
}
