package com.simulator.domain.estimation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.engine.GjrGarchProcess;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.engine.SeededRandomProvider;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class GjrGarchFilterTest {

  private static final GjrGarchParameters PARAMETERS =
      new GjrGarchParameters(0.08, 0.25, 0.05, 0.85, 0.10, 6);
  // σ diaria = 0,01 y ν = 4: la densidad de la t4 tiene forma cerrada y vale 3/8 en 0.
  private static final GjrGarchParameters UNIT_PERCENT_T4 =
      new GjrGarchParameters(0, Math.sqrt(252) * 0.01, 0.05, 0.85, 0.10, 4);
  private static final double PEAK_LOG_DENSITY = Math.log(0.375 * Math.sqrt(2)) - Math.log(0.01);

  private static double[] simulatedReturns(GjrGarchProcess process, int sessions) {
    RandomProvider random = new SeededRandomProvider(42);
    double[] returns = new double[sessions];
    for (int i = 0; i < sessions; i++) {
      returns[i] = process.logReturn(1, random);
      process.endSession();
    }
    return returns;
  }

  private static double[] simulatedReturns(int sessions) {
    return simulatedReturns(new GjrGarchProcess(PARAMETERS), sessions);
  }

  private static double returnWithShock(GjrGarchParameters parameters, double shock) {
    return shock - 0.5 * parameters.dailyLongRunVariance();
  }

  private static double logLikelihood(double[] returns, GjrGarchParameters parameters) {
    return GjrGarchFilter.of(returns, parameters).logLikelihood();
  }

  @Test
  void single_return_without_shock_has_the_peak_density() {
    double[] returns = {returnWithShock(UNIT_PERCENT_T4, 0)};

    assertThat(logLikelihood(returns, UNIT_PERCENT_T4)).isCloseTo(PEAK_LOG_DENSITY, within(1e-12));
  }

  @Test
  void density_matches_the_student_t_in_the_tail() {
    double[] returns = {returnWithShock(UNIT_PERCENT_T4, 0.02)};
    double x = 2 * Math.sqrt(2);

    double expected = PEAK_LOG_DENSITY - 2.5 * Math.log(1 + x * x / 4);
    assertThat(logLikelihood(returns, UNIT_PERCENT_T4)).isCloseTo(expected, within(1e-12));
  }

  @Test
  void filters_the_variance_of_the_simulated_process() {
    GjrGarchProcess process = new GjrGarchProcess(PARAMETERS);
    double[] returns = simulatedReturns(process, 500);
    double volatility = process.dailyLogVolatility();

    double expected = volatility * volatility;
    assertThat(GjrGarchFilter.of(returns, PARAMETERS).nextDailyVariance())
        .isCloseTo(expected, within(expected * 1e-9));
  }

  @Test
  void likelihood_adds_over_sessions() {
    GjrGarchParameters constantVariance = new GjrGarchParameters(0.08, 0.25, 0, 0, 0, 6);
    double[] returns = {0.012, -0.031, 0.0004, 0.027, -0.008};

    double sum =
        Arrays.stream(returns).map(r -> logLikelihood(new double[] {r}, constantVariance)).sum();

    assertThat(logLikelihood(returns, constantVariance))
        .isCloseTo(sum, within(Math.abs(sum) * 1e-12));
  }

  @Test
  void later_returns_do_not_change_an_earlier_filter() {
    double[] series = simulatedReturns(500);
    GjrGarchFilter truncated = GjrGarchFilter.of(Arrays.copyOf(series, 300), UNIT_PERCENT_T4);
    double variance = truncated.nextDailyVariance();
    double shock = series[300] + 0.5 * variance;

    GjrGarchFilter longer = GjrGarchFilter.of(Arrays.copyOf(series, 301), UNIT_PERCENT_T4);

    // La verosimilitud es la del prefijo más el término de la sesión nueva: nada de lo ya
    // acumulado puede depender de rendimientos posteriores (p. ej. vía la varianza inicial).
    double term =
        Math.log(0.375 * Math.sqrt(2))
            - 0.5 * Math.log(variance)
            - 2.5 * Math.log(1 + shock * shock / (2 * variance));
    double expected = truncated.logLikelihood() + term;
    assertThat(longer.logLikelihood()).isCloseTo(expected, within(Math.abs(expected) * 1e-12));
    double nextVariance = UNIT_PERCENT_T4.nextVariance(variance, shock);
    assertThat(longer.nextDailyVariance()).isCloseTo(nextVariance, within(nextVariance * 1e-12));
  }

  @Test
  void true_parameters_beat_wrong_ones() {
    double[] returns = simulatedReturns(5_000);

    double truth = logLikelihood(returns, PARAMETERS);

    assertThat(truth)
        .isGreaterThan(
            logLikelihood(returns, new GjrGarchParameters(0.08, 0.50, 0.05, 0.85, 0.10, 6)))
        .isGreaterThan(
            logLikelihood(returns, new GjrGarchParameters(0.08, 0.25, 0.05, 0.85, 0.10, 50)));
  }

  static Stream<double[]> invalidReturns() {
    return Stream.of(
        new double[0],
        new double[] {0.01, Double.NaN},
        new double[] {Double.POSITIVE_INFINITY, 0.01},
        new double[] {0.01, Double.NEGATIVE_INFINITY});
  }

  @ParameterizedTest
  @MethodSource("invalidReturns")
  void rejects_empty_or_non_finite_returns(double[] returns) {
    assertThatIllegalArgumentException().isThrownBy(() -> GjrGarchFilter.of(returns, PARAMETERS));
  }
}
