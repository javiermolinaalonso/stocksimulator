package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.support.FixedRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GjrGarchProcessTest {

  private static final double DRIFT = 0.08;
  private static final double ALPHA = 0.05;
  private static final double BETA = 0.88;
  private static final double GAMMA = 0.06;
  private static final double NU = 7;
  private static final double DAYS = 252;
  private static final double LONG_RUN_VARIANCE = 0.25 * 0.25 / DAYS;
  private static final double OMEGA = LONG_RUN_VARIANCE * (1 - ALPHA - BETA - GAMMA / 2);
  private static final double REGIME_DRIFT = -0.22;
  private static final double REGIME_VOLATILITY = 0.45;
  private static final double REGIME_VARIANCE = REGIME_VOLATILITY * REGIME_VOLATILITY / DAYS;
  private static final double REGIME_OMEGA = REGIME_VARIANCE * (1 - ALPHA - BETA - GAMMA / 2);
  private static final double F1 = SimulationEngine.OVERNIGHT_FRACTION;
  private static final double F2 = SimulationEngine.INTRADAY_FRACTION;
  // 0,75 y 0 dan u = v = 0,5 en el método polar (w = 0,5, aceptado); con 0,25 sale el opuesto.
  private static final double Z_POSITIVE = new StudentTInnovation(NU).next(positive());

  private static FixedRandom positive() {
    return new FixedRandom(0.75, 0);
  }

  private static FixedRandom negative() {
    return new FixedRandom(0.25, 0);
  }

  private static GjrGarchParameters parameters(double gamma) {
    return new GjrGarchParameters(DRIFT, 0.25, ALPHA, BETA, gamma, NU);
  }

  private static GjrGarchProcess process(double gamma) {
    return new GjrGarchProcess(parameters(gamma));
  }

  private static double variance(GjrGarchProcess process) {
    double volatility = process.dailyLogVolatility();
    return volatility * volatility;
  }

  private static double shock(double z) {
    return Math.sqrt(LONG_RUN_VARIANCE) * (Math.sqrt(F1) + Math.sqrt(F2)) * z;
  }

  private static void session(GjrGarchProcess process, FixedRandom random) {
    process.logReturn(F1, random);
    process.logReturn(F2, random);
    process.endSession();
  }

  // Literales obtenidos con el código previo a withLevels (commit a388d11), semilla 42.
  @Test
  void explicit_path_is_pinned_bit_by_bit() {
    double[][] expected = {
      {0.015748519708717802, 0.010628278199519574, 0.006639366975050223},
      {0.015580468739812805, 7.243185899338591E-4, 0.001178594594361045},
      {0.014956175429863794, -0.011764565056455971, 0.025415502825639938},
      {0.01469027533060321, -0.0012140932688933987, 8.55810148166111E-4},
      {0.01413731906380947, 0.00809814785434502, -0.024800973461571306}
    };
    GjrGarchProcess process = process(GAMMA);
    RandomProvider random = new SeededRandomProvider(42);

    for (double[] day : expected) {
      assertThat(process.dailyLogVolatility()).isEqualTo(day[0]);
      assertThat(process.logReturn(F1, random)).isEqualTo(day[1]);
      assertThat(process.logReturn(F2, random)).isEqualTo(day[2]);
      process.endSession();
    }
  }

  @Test
  void a_regime_process_starts_at_the_shared_variance() {
    GjrGarchProcess base = process(GAMMA);
    GjrGarchProcess bear = base.withLevels(REGIME_DRIFT, REGIME_VOLATILITY);

    assertThat(bear.dailyLogVolatility()).isEqualTo(base.dailyLogVolatility());
    assertThat(bear.dailyLogVolatility()).isCloseTo(0.25 / Math.sqrt(DAYS), within(1e-15));
  }

  @Test
  void a_regime_process_uses_its_own_drift_with_the_shared_variance() {
    GjrGarchProcess bear = process(GAMMA).withLevels(REGIME_DRIFT, REGIME_VOLATILITY);
    double expected =
        F1 * (REGIME_DRIFT / DAYS - LONG_RUN_VARIANCE / 2)
            + Math.sqrt(LONG_RUN_VARIANCE * F1) * Z_POSITIVE;

    assertThat(bear.logReturn(F1, positive())).isCloseTo(expected, within(1e-15));
  }

  @Test
  void a_regime_session_updates_the_shared_variance_with_its_own_omega() {
    GjrGarchProcess base = process(GAMMA);
    GjrGarchProcess bear = base.withLevels(REGIME_DRIFT, REGIME_VOLATILITY);
    session(bear, negative());

    double e = shock(-Z_POSITIVE);
    double expected = REGIME_OMEGA + (ALPHA + GAMMA) * e * e + BETA * LONG_RUN_VARIANCE;
    assertThat(variance(bear)).isCloseTo(expected, within(expected * 1e-12));
    assertThat(base.dailyLogVolatility()).isEqualTo(bear.dailyLogVolatility());
  }

  @Test
  void switching_regime_keeps_the_conditional_variance() {
    GjrGarchProcess base = process(GAMMA);
    GjrGarchProcess bear = base.withLevels(REGIME_DRIFT, REGIME_VOLATILITY);
    session(base, positive());

    assertThat(bear.dailyLogVolatility()).isEqualTo(base.dailyLogVolatility());

    double previous = variance(bear);
    bear.endSession();
    double expected = REGIME_OMEGA + BETA * previous;
    assertThat(variance(bear)).isCloseTo(expected, within(expected * 1e-12));

    for (int i = 0; i < 2000; i++) {
      bear.endSession();
    }
    double limit = REGIME_OMEGA / (1 - BETA);
    assertThat(variance(bear)).isCloseTo(limit, within(limit * 1e-9));
  }

  @Test
  void regime_processes_share_the_session_shock() {
    GjrGarchProcess base = process(GAMMA);
    GjrGarchProcess bear = base.withLevels(REGIME_DRIFT, REGIME_VOLATILITY);

    base.logReturn(F1, positive());
    bear.logReturn(F2, positive());
    bear.endSession();

    double e = shock(Z_POSITIVE);
    double afterShock = REGIME_OMEGA + ALPHA * e * e + BETA * LONG_RUN_VARIANCE;
    assertThat(variance(bear)).isCloseTo(afterShock, within(afterShock * 1e-12));

    double previous = variance(bear);
    base.endSession();
    double expected = OMEGA + BETA * previous;
    assertThat(variance(base)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void same_levels_repeat_the_path_bit_by_bit() {
    assertSamePath(process(GAMMA).withLevels(DRIFT, 0.25), process(GAMMA));
  }

  @ParameterizedTest
  @CsvSource({"0.08, 0", "NaN, 0.25"})
  void rejects_invalid_regime_levels(double drift, double volatility) {
    GjrGarchProcess base = process(GAMMA);

    assertThatThrownBy(() -> base.withLevels(drift, volatility))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void z_oracle_is_positive_and_symmetric() {
    assertThat(Z_POSITIVE).isPositive();
    assertThat(new StudentTInnovation(NU).next(negative())).isCloseTo(-Z_POSITIVE, within(1e-15));
  }

  @Test
  void starts_at_the_long_run_variance() {
    assertThat(process(GAMMA).dailyLogVolatility())
        .isCloseTo(0.25 / Math.sqrt(DAYS), within(1e-15));
  }

  @Test
  void starts_at_the_given_daily_variance() {
    GjrGarchProcess process = GjrGarchProcess.startingAt(parameters(GAMMA), 4e-4);

    assertThat(process.dailyLogVolatility()).isCloseTo(0.02, within(1e-15));
  }

  @Test
  void starting_at_the_long_run_variance_repeats_the_default_path() {
    GjrGarchParameters parameters = parameters(GAMMA);

    assertSamePath(
        GjrGarchProcess.startingAt(parameters, parameters.dailyLongRunVariance()), process(GAMMA));
  }

  @Test
  void given_variance_reverts_with_the_persistence() {
    GjrGarchProcess process = GjrGarchProcess.startingAt(parameters(GAMMA), 4e-4);

    process.endSession();

    double expected = OMEGA + BETA * 4e-4;
    assertThat(variance(process)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void processes_started_apart_do_not_share_state() {
    GjrGarchParameters parameters = parameters(GAMMA);
    GjrGarchProcess advanced = GjrGarchProcess.startingAt(parameters, 4e-4);
    GjrGarchProcess untouched = GjrGarchProcess.startingAt(parameters, 4e-4);
    double initial = untouched.dailyLogVolatility();

    session(advanced, negative());

    assertThat(advanced.dailyLogVolatility()).isNotEqualTo(initial);
    assertThat(untouched.dailyLogVolatility()).isEqualTo(initial);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -1e-4, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_an_invalid_starting_variance(double dailyVariance) {
    GjrGarchParameters parameters = parameters(GAMMA);

    assertThatThrownBy(() -> GjrGarchProcess.startingAt(parameters, dailyVariance))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void fraction_return_uses_the_conditional_variance() {
    double expected =
        F1 * (DRIFT / DAYS - LONG_RUN_VARIANCE / 2)
            + Math.sqrt(LONG_RUN_VARIANCE * F1) * Z_POSITIVE;

    assertThat(process(GAMMA).logReturn(F1, positive())).isCloseTo(expected, within(1e-15));
  }

  @Test
  void variance_does_not_change_within_a_session() {
    GjrGarchProcess process = process(GAMMA);
    double initial = process.dailyLogVolatility();

    process.logReturn(F1, positive());
    process.logReturn(F2, positive());

    assertThat(process.dailyLogVolatility()).isEqualTo(initial);
  }

  @Test
  void positive_shock_updates_variance_with_alpha() {
    GjrGarchProcess process = process(GAMMA);
    session(process, positive());

    double e = shock(Z_POSITIVE);
    double expected = OMEGA + ALPHA * e * e + BETA * LONG_RUN_VARIANCE;
    assertThat(variance(process)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void negative_shock_adds_gamma() {
    GjrGarchProcess process = process(GAMMA);
    session(process, negative());

    double e = shock(-Z_POSITIVE);
    double expected = OMEGA + (ALPHA + GAMMA) * e * e + BETA * LONG_RUN_VARIANCE;
    assertThat(variance(process)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void without_gamma_both_signs_give_the_same_variance() {
    GjrGarchProcess up = process(0);
    GjrGarchProcess down = process(0);
    session(up, positive());
    session(down, negative());

    assertThat(variance(down)).isCloseTo(variance(up), within(variance(up) * 1e-12));
  }

  @Test
  void a_session_without_shock_decays_to_omega_over_one_minus_beta() {
    GjrGarchProcess process = process(GAMMA);

    process.endSession();
    double expected = OMEGA + BETA * LONG_RUN_VARIANCE;
    assertThat(variance(process)).isCloseTo(expected, within(expected * 1e-12));

    for (int i = 0; i < 2000; i++) {
      process.endSession();
    }
    double limit = OMEGA / (1 - BETA);
    assertThat(variance(process)).isCloseTo(limit, within(limit * 1e-9));
  }

  @Test
  void the_shock_is_cleared_after_each_session() {
    GjrGarchProcess process = process(GAMMA);
    session(process, positive());
    double afterShock = variance(process);

    process.endSession();

    double expected = OMEGA + BETA * afterShock;
    assertThat(variance(process)).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void next_session_uses_the_updated_variance() {
    GjrGarchProcess process = process(GAMMA);
    session(process, positive());
    double e = shock(Z_POSITIVE);
    double updated = OMEGA + ALPHA * e * e + BETA * LONG_RUN_VARIANCE;

    double actual = process.logReturn(F1, positive());

    double expected = F1 * (DRIFT / DAYS - updated / 2) + Math.sqrt(updated * F1) * Z_POSITIVE;
    assertThat(actual).isCloseTo(expected, within(1e-15));
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -0.1, 1.0001, Double.NaN})
  void rejects_a_day_fraction_outside_zero_one(double fraction) {
    GjrGarchProcess process = process(GAMMA);

    assertThatThrownBy(() -> process.logReturn(fraction, positive()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void accepts_a_whole_day_fraction() {
    GjrGarchProcess process = process(GAMMA);

    assertThatCode(() -> process.logReturn(1, positive())).doesNotThrowAnyException();
  }

  @Test
  void same_seed_gives_the_same_path() {
    assertSamePath(process(GAMMA), process(GAMMA));
  }

  private static void assertSamePath(GjrGarchProcess first, GjrGarchProcess second) {
    RandomProvider randomFirst = new SeededRandomProvider(42);
    RandomProvider randomSecond = new SeededRandomProvider(42);

    for (int day = 0; day < 1000; day++) {
      assertThat(Double.doubleToLongBits(second.dailyLogVolatility()))
          .isEqualTo(Double.doubleToLongBits(first.dailyLogVolatility()));
      double a1 = first.logReturn(F1, randomFirst);
      double a2 = first.logReturn(F2, randomFirst);
      first.endSession();
      double b1 = second.logReturn(F1, randomSecond);
      double b2 = second.logReturn(F2, randomSecond);
      second.endSession();
      assertThat(Double.doubleToLongBits(b1)).isEqualTo(Double.doubleToLongBits(a1));
      assertThat(Double.doubleToLongBits(b2)).isEqualTo(Double.doubleToLongBits(a2));
    }
    assertThat(second.dailyLogVolatility()).isEqualTo(first.dailyLogVolatility());
  }
}
