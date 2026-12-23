package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GjrGarchParametersTest {

  private static GjrGarchParameters defaults() {
    return new GjrGarchParameters(0.08, 0.25, 0.05, 0.88, 0.06, 7);
  }

  @Test
  void persistence_counts_half_of_gamma() {
    assertThat(defaults().persistence()).isCloseTo(0.96, within(1e-12));
  }

  @Test
  void daily_long_run_variance_is_annual_variance_over_trading_days() {
    assertThat(defaults().dailyLongRunVariance()).isCloseTo(0.0625 / 252, within(1e-15));
  }

  @Test
  void daily_drift_spreads_the_annual_drift_over_252_sessions() {
    GjrGarchParameters parameters = new GjrGarchParameters(0.252, 0.25, 0.05, 0.88, 0.06, 7);

    assertThat(parameters.dailyDrift()).isCloseTo(0.001, within(1e-15));
  }

  @Test
  void omega_pins_the_long_run_variance() {
    GjrGarchParameters parameters = defaults();

    assertThat(parameters.omega())
        .isCloseTo(parameters.dailyLongRunVariance() * (1 - 0.96), within(1e-15));
  }

  @Test
  void next_variance_after_a_positive_shock_uses_alpha() {
    double expected = defaults().omega() + 0.05 * 4e-4 + 0.88 * 1e-4;

    assertThat(defaults().nextVariance(1e-4, 0.02)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void next_variance_after_a_negative_shock_adds_gamma() {
    double expected = defaults().omega() + 0.11 * 4e-4 + 0.88 * 1e-4;

    assertThat(defaults().nextVariance(1e-4, -0.02)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void next_variance_without_shock_ignores_gamma() {
    double expected = defaults().omega() + 0.88 * 1e-4;

    assertThat(defaults().nextVariance(1e-4, 0)).isCloseTo(expected, within(expected * 1e-12));
  }

  @ParameterizedTest
  @CsvSource({
    "NaN, 0.25, 0.05, 0.88, 0.06, 7",
    "Infinity, 0.25, 0.05, 0.88, 0.06, 7",
    "0.08, NaN, 0.05, 0.88, 0.06, 7",
    "0.08, Infinity, 0.05, 0.88, 0.06, 7",
    "0.08, 0.25, NaN, 0.88, 0.06, 7",
    "0.08, 0.25, 0.05, NaN, 0.06, 7",
    "0.08, 0.25, 0.05, 0.88, NaN, 7",
    "0.08, 0.25, 0.05, 0.88, 0.06, NaN",
    "0.08, 0.25, 0.05, 0.88, 0.06, Infinity",
    "0.08, 0, 0.05, 0.88, 0.06, 7",
    "0.08, -0.1, 0.05, 0.88, 0.06, 7",
    "0.08, 0.25, -0.01, 0.88, 0.06, 7",
    "0.08, 0.25, 1, 0, 0, 7",
    "0.08, 0.25, 0.05, -0.01, 0.06, 7",
    "0.08, 0.25, 0, 1, 0, 7",
    "0.08, 0.25, 0.05, 0.88, -0.01, 7",
    "0.08, 0.25, 0, 0, 1, 7",
    "0.08, 0.25, 0.05, 0.88, 0.06, 2",
    "0.08, 0.25, 0.05, 0.88, 0.06, 1.5",
    "0.08, 0.25, 0.05, 0.88, 0.06, -3",
    "0.08, 0.25, 0.5, 0.5, 0, 7",
    "0.08, 0.25, 0.25, 0.5, 0.5, 7",
    "0.08, 0.25, 0.1, 0.9, 0.1, 7"
  })
  void rejects_invalid_parameters(
      double drift, double volatility, double alpha, double beta, double gamma, double nu) {
    assertThatThrownBy(() -> new GjrGarchParameters(drift, volatility, alpha, beta, gamma, nu))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @CsvSource({
    "-0.5, 0.01, 0, 0, 0, 2.0001",
    "0.08, 0.25, 0.05, 0.88, 0, 7",
    "0.08, 0.25, 0.25, 0.5, 0.49, 100"
  })
  void accepts_valid_parameters(
      double drift, double volatility, double alpha, double beta, double gamma, double nu) {
    assertThatCode(() -> new GjrGarchParameters(drift, volatility, alpha, beta, gamma, nu))
        .doesNotThrowAnyException();
  }
}
