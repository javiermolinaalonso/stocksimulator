package com.simulator.domain.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DecimalParameterTest {

  private static final DecimalParameter ALPHA =
      new DecimalParameter("alpha", "α (reacción)", 0.05, 0.0, 1.0);
  private static final DecimalParameter DEGREES =
      new DecimalParameter("degreesOfFreedom", "ν (colas)", 7.0, 2.0, 100.0);
  private static final DecimalParameter FRACTIONAL =
      new DecimalParameter("x", "x", 0.5, 0.25, 0.75);

  @Test
  void returns_default_when_not_given() {
    assertThat(ALPHA.resolve(null)).isEqualTo(0.05);
    assertThat(DEGREES.resolve(null)).isEqualTo(7.0);
  }

  @Test
  void parses_value_ignoring_surrounding_whitespace() {
    assertThat(ALPHA.resolve(" 0.05 ")).isEqualTo(0.05);
  }

  @Test
  void accepts_both_bounds_inclusive() {
    assertThat(ALPHA.resolve("0")).isEqualTo(0.0);
    assertThat(ALPHA.resolve("1")).isEqualTo(1.0);
    assertThat(DEGREES.resolve("2")).isEqualTo(2.0);
    assertThat(DEGREES.resolve("100")).isEqualTo(100.0);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.05, 0.88, 0.06, 7.0, 2.0001})
  void round_trips_through_text_without_loss_and_without_scaling(double value) {
    DecimalParameter parameter = new DecimalParameter("p", "P", 7.0, 0.0, 100.0);

    Object resolved = parameter.resolve(Double.toString(value));

    assertThat(Double.doubleToLongBits((Double) resolved))
        .isEqualTo(Double.doubleToLongBits(value));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1.0000001", "-0.1"})
  void rejects_values_outside_alpha_range(String value) {
    assertRejected(ALPHA, value, "Debe estar entre 0 y 1");
  }

  @ParameterizedTest
  @ValueSource(strings = {"1.5", "100.5"})
  void rejects_values_outside_degrees_range(String value) {
    assertRejected(DEGREES, value, "Debe estar entre 2 y 100");
  }

  @Test
  void formats_fractional_bounds_without_noise_or_trailing_zero() {
    assertRejected(FRACTIONAL, "0.9", "Debe estar entre 0.25 y 0.75");
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "", " ", "NaN", "Infinity", "-Infinity"})
  void rejects_non_numeric_and_non_finite_values(String value) {
    assertRejected(ALPHA, value, "Debe ser un número");
  }

  @ParameterizedTest
  @CsvSource({"2.0, 0.0, 1.0", "-0.5, 0.0, 1.0", "0.5, 1.0, 0.0"})
  void rejects_default_outside_range_or_inverted_range(
      double defaultValue, double min, double max) {
    assertThatThrownBy(() -> new DecimalParameter("p", "P", defaultValue, min, max))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_default(double value) {
    assertThatThrownBy(() -> new DecimalParameter("p", "P", value, -1.0, 1.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_bounds(double value) {
    assertThatThrownBy(() -> new DecimalParameter("p", "P", 0.0, value, 1.0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DecimalParameter("p", "P", 0.0, -1.0, value))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static void assertRejected(DecimalParameter parameter, String value, String message) {
    assertThatThrownBy(() -> parameter.resolve(value))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            exception -> {
              assertThat(exception.parameter()).isEqualTo(parameter.name());
              assertThat(exception).hasMessage(message);
            });
  }
}
