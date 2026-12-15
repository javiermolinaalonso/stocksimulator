package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImpliedVolatilitySurfaceTest {

  private static final LocalDate SESSION = LocalDate.of(2026, 3, 16);
  private static final double TOLERANCE = 1e-12;
  private static final double[] HORIZONS = {
    0, 1.0 / 365, 30.0 / 365, 0.25, 0.5, 1, 2, 5, 30, 100
  };

  private static VolatilitySurfaceParameters base() {
    return new VolatilitySurfaceParameters(0.02, 0.15, 5);
  }

  private static ImpliedVolatilitySurface surface(double conditional) {
    return new ImpliedVolatilitySurface(SESSION, conditional, 0.25, base());
  }

  private static ImpliedVolatilitySurface surface(double conditional, double premium, double speed) {
    return new ImpliedVolatilitySurface(
        SESSION, conditional, 0.25, new VolatilitySurfaceParameters(premium, 0.15, speed));
  }

  static Stream<Arguments> referenceValues() {
    return Stream.of(
        Arguments.of(0, 0.42, 0.12),
        Arguments.of(1.0 / 365, 0.41915906508167783, 0.1216505715918057),
        Arguments.of(30.0 / 365, 0.39720256698643647, 0.15789258458397962),
        Arguments.of(0.25, 0.36328694281514756, 0.19876726212597712),
        Arguments.of(0.5, 0.3330190400817506, 0.22676152444318953),
        Arguments.of(1, 0.3057131408643059, 0.24754561999738414),
        Arguments.of(2, 0.2885299466445848, 0.25894066036370017),
        Arguments.of(5, 0.2775608041491855, 0.26563132345420504));
  }

  @ParameterizedTest
  @MethodSource("referenceValues")
  void atm_volatility_matches_reference_values(double years, double high, double low) {
    assertThat(surface(0.40).atmVolatility(years)).isCloseTo(high, within(TOLERANCE));
    assertThat(surface(0.10).atmVolatility(years)).isCloseTo(low, within(TOLERANCE));
  }

  static Stream<Arguments> conditionalAndPremium() {
    return Stream.of(0.0, 0.10, 0.40, 1.2)
        .flatMap(c -> Stream.of(0.0, 0.02, 0.05).map(p -> Arguments.of(c, p)));
  }

  @ParameterizedTest
  @MethodSource("conditionalAndPremium")
  void short_atm_starts_at_conditional_volatility_plus_premium(
      double conditional, double premium) {
    double expected = Math.max(conditional + premium, ImpliedVolatilitySurface.MIN_VOLATILITY);

    assertThat(surface(conditional, premium, 5).atmVolatility(0))
        .isCloseTo(expected, within(TOLERANCE));
  }

  @Test
  void is_continuous_at_zero() {
    var surface = surface(0.40);

    assertThat(Math.abs(surface.atmVolatility(1e-12) - surface.atmVolatility(0))).isLessThan(1e-9);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 0.02, 0.05})
  void premium_shifts_the_whole_term_structure(double premium) {
    var surface = surface(0.25, premium, 5);

    for (double years : new double[] {0, 1.0 / 365, 0.7, 2, 30}) {
      assertThat(surface.atmVolatility(years)).isCloseTo(0.25 + premium, within(TOLERANCE));
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.10, 0.40})
  void atm_volatility_reverts_to_long_run_plus_premium(double conditional) {
    var surface = surface(conditional);

    double previous = Double.POSITIVE_INFINITY;
    for (double years : HORIZONS) {
      double distance = Math.abs(surface.atmVolatility(years) - 0.27);
      assertThat(distance).isLessThan(previous);
      previous = distance;
    }
    assertThat(Math.abs(surface.atmVolatility(100) - 0.27)).isLessThan(1e-3);
  }

  @Test
  void atm_volatility_decreases_above_long_run_and_increases_below() {
    var high = surface(0.40);
    var low = surface(0.10);

    for (int i = 1; i < HORIZONS.length; i++) {
      assertThat(high.atmVolatility(HORIZONS[i])).isLessThan(high.atmVolatility(HORIZONS[i - 1]));
      assertThat(low.atmVolatility(HORIZONS[i])).isGreaterThan(low.atmVolatility(HORIZONS[i - 1]));
    }
  }

  @Test
  void flat_when_conditional_equals_long_run() {
    var surface = surface(0.25);

    for (double years : HORIZONS) {
      assertThat(surface.atmVolatility(years)).isCloseTo(0.27, within(TOLERANCE));
    }
  }

  @Test
  void faster_reversion_gets_closer_to_long_run() {
    var slow = surface(0.40, 0.02, 1);
    var fast = surface(0.40, 0.02, 8);

    assertThat(Math.abs(fast.atmVolatility(0.5) - 0.27))
        .isLessThan(Math.abs(slow.atmVolatility(0.5) - 0.27));
  }

  static Stream<Arguments> varianceCombinations() {
    return Stream.of(
        Arguments.of(0.40, 0.25, 0.02, 5.0),
        Arguments.of(0.10, 0.25, 0.02, 5.0),
        Arguments.of(0.25, 0.25, 0.0, 1.0),
        Arguments.of(0.0, 0.0, 0.0, 5.0),
        Arguments.of(5.0, 0.25, 0.02, 50.0),
        Arguments.of(0.01, 2.5, 0.05, 0.5));
  }

  @ParameterizedTest
  @MethodSource("varianceCombinations")
  void atm_total_variance_never_decreases(
      double conditional, double longRun, double premium, double speed) {
    var surface =
        new ImpliedVolatilitySurface(
            SESSION, conditional, longRun, new VolatilitySurfaceParameters(premium, 0.15, speed));

    double previous = 0;
    for (int i = 0; i <= 730; i++) {
      double years = i / 365.0;
      double sigma = surface.atmVolatility(years);
      double total = years * sigma * sigma;
      assertThat(sigma)
          .isBetween(ImpliedVolatilitySurface.MIN_VOLATILITY, ImpliedVolatilitySurface.MAX_VOLATILITY);
      assertThat(total).isGreaterThanOrEqualTo(previous * (1 - 1e-12));
      previous = total;
    }
  }

  @Test
  void clamps_to_bounds() {
    var floor =
        new ImpliedVolatilitySurface(SESSION, 0, 0, new VolatilitySurfaceParameters(0, 0.15, 5));

    for (double years : HORIZONS) {
      assertThat(floor.atmVolatility(years)).isEqualTo(0.05);
    }
    assertThat(surface(5.0).atmVolatility(0)).isEqualTo(3.0);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_years(double years) {
    var surface = surface(0.40);

    assertThatThrownBy(() -> surface.atmVolatility(years))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining("plazo");
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_conditional_volatility(double conditional) {
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, conditional, 0.25, base()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_long_run_volatility(double longRun) {
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, 0.4, longRun, base()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_session_and_parameters() {
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(null, 0.4, 0.25, base()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, 0.4, 0.25, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void same_input_same_output() {
    var first = surface(0.40);
    var second = surface(0.40);

    for (double years : HORIZONS) {
      assertThat(Double.doubleToLongBits(first.atmVolatility(years)))
          .isEqualTo(Double.doubleToLongBits(second.atmVolatility(years)));
    }
  }
}
