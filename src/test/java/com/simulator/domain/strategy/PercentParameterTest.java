package com.simulator.domain.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PercentParameterTest {

  private static final PercentParameter DRIFT =
      new PercentParameter("annualDrift", "Deriva anual", 0.08, -1.0, 1.0);
  private static final PercentParameter VOLATILITY =
      new PercentParameter("annualVolatility", "Volatilidad anual", 0.25, 0.0, 2.0);

  @Test
  void returns_default_when_not_given() {
    assertThat(DRIFT.resolve(null)).isEqualTo(0.08);
  }

  @Test
  void parses_value_ignoring_surrounding_whitespace() {
    assertThat(DRIFT.resolve(" 0.08 ")).isEqualTo(0.08);
  }

  @Test
  void accepts_both_bounds_inclusive() {
    assertThat(DRIFT.resolve("-1")).isEqualTo(-1.0);
    assertThat(DRIFT.resolve("1")).isEqualTo(1.0);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.08, 0.25, 0.07, 0.083, 1e-9})
  void round_trips_through_text_without_loss(double value) {
    Object resolved = DRIFT.resolve(Double.toString(value));

    assertThat(Double.doubleToLongBits((Double) resolved))
        .isEqualTo(Double.doubleToLongBits(value));
  }

  @Test
  void keeps_the_fraction_as_given() {
    assertThat(DRIFT.resolve("0.07")).isEqualTo(0.07);
  }

  @ParameterizedTest
  @ValueSource(strings = {"1.0000001", "-1.5"})
  void rejects_values_outside_drift_range(String value) {
    assertRejected(DRIFT, value, "Debe estar entre -100 % y 100 %");
  }

  @ParameterizedTest
  @ValueSource(strings = {"2.5", "-0.1"})
  void rejects_values_outside_volatility_range(String value) {
    assertRejected(VOLATILITY, value, "Debe estar entre 0 % y 200 %");
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "", " ", "NaN", "Infinity", "-Infinity"})
  void rejects_non_numeric_and_non_finite_values(String value) {
    assertRejected(DRIFT, value, "Debe ser un número");
  }

  @ParameterizedTest
  @CsvSource({"2.0, 0.0, 1.0", "-0.5, 0.0, 1.0", "0.5, 1.0, 0.0"})
  void rejects_default_outside_range_or_inverted_range(
      double defaultValue, double min, double max) {
    assertThatThrownBy(() -> new PercentParameter("p", "P", defaultValue, min, max))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_default(double value) {
    assertThatThrownBy(() -> new PercentParameter("p", "P", value, -1.0, 1.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_bounds(double value) {
    assertThatThrownBy(() -> new PercentParameter("p", "P", 0.0, value, 1.0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PercentParameter("p", "P", 0.0, -1.0, value))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static void assertRejected(PercentParameter parameter, String value, String message) {
    assertThatThrownBy(() -> parameter.resolve(value))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            exception -> {
              assertThat(exception.parameter()).isEqualTo(parameter.name());
              assertThat(exception).hasMessage(message);
            });
  }
}
