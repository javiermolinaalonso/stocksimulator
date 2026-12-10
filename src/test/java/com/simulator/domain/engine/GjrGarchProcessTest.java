package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.support.FixedRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

  private static GjrGarchProcess process(double gamma) {
    return new GjrGarchProcess(new GjrGarchParameters(DRIFT, 0.25, ALPHA, BETA, gamma, NU));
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
    GjrGarchProcess first = process(GAMMA);
    GjrGarchProcess second = process(GAMMA);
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
