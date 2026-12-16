package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.OptionalDouble;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class MarketImpliedVolatilityTest {

  private static final double SPOT = 100;
  private static final double RATE = 0.045;
  private static final double DIVIDEND = 0.015;
  private static final double ROUND_TRIP_TOLERANCE = 1e-8;
  private static final double MIN_VEGA_POINTS = 1e-6;

  private static final double BOUND_SPOT = 100;
  private static final double BOUND_STRIKE = 100;
  private static final double BOUND_YEARS = 1;
  private static final double BOUND_RATE = 0.05;
  private static final double BOUND_DIVIDEND = 0.02;

  static Stream<Arguments> roundTripCases() {
    Stream.Builder<Arguments> cases = Stream.builder();
    for (OptionType type : OptionType.values()) {
      for (double strike : new double[] {80, 100, 125}) {
        for (double years : new double[] {30.0 / 365.0, 0.5, 2}) {
          for (double vol : new double[] {0.05, 0.2, 0.8, 2.5}) {
            cases.add(Arguments.of(type, strike, years, vol));
          }
        }
      }
    }
    return cases.build();
  }

  @ParameterizedTest
  @MethodSource("roundTripCases")
  void round_trips_black_scholes(OptionType type, double strike, double years, double vol) {
    OptionValuation valuation = BlackScholes.value(type, SPOT, strike, years, vol, RATE, DIVIDEND);
    assumeTrue(valuation.vega() >= MIN_VEGA_POINTS);

    OptionalDouble solved =
        MarketImpliedVolatility.solve(type, valuation.price(), SPOT, strike, years, RATE, DIVIDEND);

    assertThat(solved).isPresent();
    assertThat(solved.getAsDouble()).isCloseTo(vol, within(ROUND_TRIP_TOLERANCE));
  }

  @Test
  void merton_example_inverts_to_twenty_percent() {
    OptionalDouble solved =
        MarketImpliedVolatility.solve(OptionType.CALL, 51.83, 930, 900, 2.0 / 12.0, 0.08, 0.03);

    assertThat(solved).isPresent();
    assertThat(solved.getAsDouble()).isCloseTo(0.20, within(1e-3));
  }

  @Test
  void bounds_with_dividend() {
    double callUpper = BOUND_SPOT * Math.exp(-BOUND_DIVIDEND);
    double discountedStrike = BOUND_STRIKE * Math.exp(-BOUND_RATE * BOUND_YEARS);
    double callLower = callUpper - discountedStrike;

    assertThat(callLower).isCloseTo(2.896924880604129, within(1e-12));
    assertThat(callWithin(2.8)).isFalse();
    assertThat(callWithin(callLower)).isFalse();
    assertThat(callWithin(3.0)).isTrue();
    assertThat(callWithin(callUpper)).isFalse();
    assertThat(callWithin(callUpper - 0.01)).isTrue();

    assertThat(putWithin(BOUND_STRIKE, 0)).isFalse();
    assertThat(putWithin(BOUND_STRIKE, 0.01)).isTrue();
    assertThat(putWithin(BOUND_STRIKE, discountedStrike - 0.01)).isTrue();
    assertThat(putWithin(BOUND_STRIKE, discountedStrike)).isFalse();
    assertThat(putWithin(BOUND_STRIKE, discountedStrike + 0.01)).isFalse();
  }

  @Test
  void put_lower_bound_is_positive_when_discounted_strike_exceeds_forward() {
    double discountedStrike = 120 * Math.exp(-BOUND_RATE * BOUND_YEARS);
    double discountedSpot = BOUND_SPOT * Math.exp(-BOUND_DIVIDEND * BOUND_YEARS);
    double lower = discountedStrike - discountedSpot;

    assertThat(putWithin(120, lower - 0.01)).isFalse();
    assertThat(putWithin(120, lower + 0.01)).isTrue();
  }

  @ParameterizedTest
  @MethodSource("outOfBoundsPrices")
  void out_of_bounds_has_no_volatility(OptionType type, double price) {
    assertThat(
            MarketImpliedVolatility.solve(
                type, price, BOUND_SPOT, BOUND_STRIKE, BOUND_YEARS, BOUND_RATE, BOUND_DIVIDEND))
        .isEmpty();
  }

  static Stream<Arguments> outOfBoundsPrices() {
    return Stream.of(
        Arguments.of(OptionType.CALL, 0.0),
        Arguments.of(OptionType.CALL, 2.8),
        Arguments.of(OptionType.CALL, 100 * Math.exp(-0.02)),
        Arguments.of(OptionType.CALL, 99.0),
        Arguments.of(OptionType.PUT, 0.0),
        Arguments.of(OptionType.PUT, 100 * Math.exp(-0.05)),
        Arguments.of(OptionType.PUT, 99.0));
  }

  @ParameterizedTest
  @EnumSource(OptionType.class)
  void zero_time_has_no_volatility(OptionType type) {
    assertThat(MarketImpliedVolatility.solve(type, 5, 100, 100, 0, RATE, DIVIDEND)).isEmpty();
  }

  @ParameterizedTest
  @EnumSource(OptionType.class)
  void volatility_above_the_solver_range_is_empty(OptionType type) {
    double price = BlackScholes.value(type, 100, 100, 1, 6.0, 0.05, 0.02).price();

    assertThat(MarketImpliedVolatility.solve(type, price, 100, 100, 1, 0.05, 0.02)).isEmpty();
  }

  // Strike en el forward (S·e^((r−q)T)): con d1 ≈ 0 el precio con σ = 0,0005 sigue por encima de la
  // cota inferior (0) y por debajo del precio con σ = 0,001.
  @ParameterizedTest
  @EnumSource(OptionType.class)
  void price_inside_bounds_below_the_solver_range_is_empty(OptionType type) {
    double strike = 100 * Math.exp((0.05 - 0.02) * 1);
    double price = BlackScholes.value(type, 100, strike, 1, 0.0005, 0.05, 0.02).price();

    assertThat(MarketImpliedVolatility.withinBounds(type, price, 100, strike, 1, 0.05, 0.02))
        .isTrue();
    assertThat(MarketImpliedVolatility.solve(type, price, 100, strike, 1, 0.05, 0.02)).isEmpty();
  }

  @Test
  void solver_range_constants_are_published() {
    assertThat(MarketImpliedVolatility.MIN_SOLVER_VOLATILITY).isEqualTo(0.001);
    assertThat(MarketImpliedVolatility.MAX_SOLVER_VOLATILITY).isEqualTo(5.0);
  }

  @ParameterizedTest
  @MethodSource("nonFinitePrices")
  void non_finite_price_is_empty(double price) {
    assertThat(MarketImpliedVolatility.solve(OptionType.CALL, price, 100, 100, 1, 0.05, 0.02))
        .isEmpty();
    assertThat(
            MarketImpliedVolatility.withinBounds(OptionType.CALL, price, 100, 100, 1, 0.05, 0.02))
        .isFalse();
  }

  static Stream<Double> nonFinitePrices() {
    return Stream.of(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
  }

  @ParameterizedTest
  @MethodSource("invalidInputs")
  void invalid_spot_strike_or_years_throw(double spot, double strike, double years) {
    assertThatThrownBy(() ->
            MarketImpliedVolatility.solve(OptionType.CALL, 5, spot, strike, years, RATE, DIVIDEND))
        .isInstanceOf(InvalidOptionParametersException.class);
    assertThatThrownBy(() ->
            MarketImpliedVolatility.withinBounds(
                OptionType.CALL, 5, spot, strike, years, RATE, DIVIDEND))
        .isInstanceOf(InvalidOptionParametersException.class);
  }

  static Stream<Arguments> invalidInputs() {
    return Stream.of(
        Arguments.of(0.0, 100.0, 1.0),
        Arguments.of(-1.0, 100.0, 1.0),
        Arguments.of(Double.NaN, 100.0, 1.0),
        Arguments.of(100.0, 0.0, 1.0),
        Arguments.of(100.0, -5.0, 1.0),
        Arguments.of(100.0, Double.POSITIVE_INFINITY, 1.0),
        Arguments.of(100.0, 100.0, -0.1),
        Arguments.of(100.0, 100.0, Double.NaN));
  }

  @Test
  void same_inputs_same_result() {
    OptionalDouble first =
        MarketImpliedVolatility.solve(OptionType.PUT, 7.123, 100, 105, 0.4, RATE, DIVIDEND);
    OptionalDouble second =
        MarketImpliedVolatility.solve(OptionType.PUT, 7.123, 100, 105, 0.4, RATE, DIVIDEND);

    assertThat(first).isPresent();
    assertThat(Double.doubleToLongBits(first.getAsDouble()))
        .isEqualTo(Double.doubleToLongBits(second.getAsDouble()));
  }

  private static boolean callWithin(double price) {
    return MarketImpliedVolatility.withinBounds(
        OptionType.CALL, price, BOUND_SPOT, BOUND_STRIKE, BOUND_YEARS, BOUND_RATE, BOUND_DIVIDEND);
  }

  private static boolean putWithin(double strike, double price) {
    return MarketImpliedVolatility.withinBounds(
        OptionType.PUT, price, BOUND_SPOT, strike, BOUND_YEARS, BOUND_RATE, BOUND_DIVIDEND);
  }
}
