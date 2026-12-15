package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class BlackScholesTest {

  private static final double TOLERANCE = 1e-9;
  private static final double DAY = 1.0 / 365.0;

  private static final double[] SPOTS = {1, 50, 95, 100, 105, 200, 1000};
  private static final double[] PARITY_TIMES = {0, DAY, 30 * DAY, 0.5, 2};
  private static final double[] PARITY_VOLS = {0.05, 0.2, 1.0, 3.0};
  private static final double[] PARITY_RATES = {-0.01, 0, 0.04, 0.10};

  private static OptionValuation value(
      OptionType type, double spot, double strike, double years, double vol, double rate) {
    return BlackScholes.value(type, spot, strike, years, vol, rate);
  }

  private static double price(
      OptionType type, double spot, double strike, double years, double vol, double rate) {
    return value(type, spot, strike, years, vol, rate).price();
  }

  @ParameterizedTest
  @MethodSource("referencePrices")
  void prices_match_reference_values(
      double spot,
      double strike,
      double years,
      double vol,
      double rate,
      double expectedCall,
      double expectedPut) {
    assertThat(price(OptionType.CALL, spot, strike, years, vol, rate))
        .isCloseTo(expectedCall, within(TOLERANCE));
    assertThat(price(OptionType.PUT, spot, strike, years, vol, rate))
        .isCloseTo(expectedPut, within(TOLERANCE));
  }

  static Stream<Arguments> referencePrices() {
    return Stream.of(
        Arguments.of(100.0, 100.0, 1.0, 0.20, 0.05, 10.450583572185565, 5.573526022256971),
        Arguments.of(42.0, 40.0, 0.5, 0.20, 0.10, 4.759422392871532, 0.8085993729000922),
        Arguments.of(100.0, 100.0, 1.0, 0.20, 0.0, 7.965567455405804, 7.965567455405804));
  }

  @Test
  void call_greeks_match_reference_values() {
    OptionValuation call = value(OptionType.CALL, 100, 100, 1, 0.20, 0.05);
    assertThat(call.delta()).isCloseTo(0.6368306511756191, within(TOLERANCE));
    assertThat(call.gamma()).isCloseTo(0.018762017345846895, within(TOLERANCE));
    assertThat(call.vega()).isCloseTo(0.3752403469169379, within(TOLERANCE));
    assertThat(call.theta()).isCloseTo(-0.0175726782094197, within(TOLERANCE));
  }

  @Test
  void put_greeks_match_reference_values() {
    OptionValuation put = value(OptionType.PUT, 100, 100, 1, 0.20, 0.05);
    assertThat(put.delta()).isCloseTo(-0.3631693488243809, within(TOLERANCE));
    assertThat(put.gamma()).isCloseTo(0.018762017345846895, within(TOLERANCE));
    assertThat(put.vega()).isCloseTo(0.3752403469169379, within(TOLERANCE));
    assertThat(put.theta()).isCloseTo(-0.0045421381477661, within(TOLERANCE));
  }

  @Test
  void put_call_parity_holds() {
    for (double spot : SPOTS) {
      for (double years : PARITY_TIMES) {
        for (double vol : PARITY_VOLS) {
          for (double rate : PARITY_RATES) {
            double call = price(OptionType.CALL, spot, 100, years, vol, rate);
            double put = price(OptionType.PUT, spot, 100, years, vol, rate);
            double forward = spot - 100 * Math.exp(-rate * years);
            assertThat(call - put)
                .as("S=%s T=%s sigma=%s r=%s", spot, years, vol, rate)
                .isCloseTo(forward, within(TOLERANCE));
          }
        }
      }
    }
  }

  @Test
  void delta_parity_holds() {
    for (double spot : SPOTS) {
      for (double years : PARITY_TIMES) {
        for (double vol : PARITY_VOLS) {
          for (double rate : PARITY_RATES) {
            double call = value(OptionType.CALL, spot, 100, years, vol, rate).delta();
            double put = value(OptionType.PUT, spot, 100, years, vol, rate).delta();
            assertThat(call - put)
                .as("S=%s T=%s sigma=%s r=%s", spot, years, vol, rate)
                .isCloseTo(1.0, within(1e-12));
          }
        }
      }
    }
  }

  @Test
  void expires_at_intrinsic_value() {
    assertThat(price(OptionType.CALL, 110, 100, 0, 0.3, 0.04)).isEqualTo(10.0);
    assertThat(price(OptionType.CALL, 90, 100, 0, 0.3, 0.04)).isEqualTo(0.0);
    assertThat(price(OptionType.PUT, 90, 100, 0, 0.3, 0.04)).isEqualTo(10.0);
    assertThat(price(OptionType.PUT, 110, 100, 0, 0.3, 0.04)).isEqualTo(0.0);
    assertThat(price(OptionType.CALL, 100, 100, 0, 0.3, 0.04)).isEqualTo(0.0);
    assertThat(price(OptionType.PUT, 100, 100, 0, 0.3, 0.04)).isEqualTo(0.0);
  }

  @ParameterizedTest
  @MethodSource("expiryDeltas")
  void greeks_at_expiry(double spot, double callDelta, double putDelta) {
    OptionValuation call = value(OptionType.CALL, spot, 100, 0, 0.3, 0.04);
    OptionValuation put = value(OptionType.PUT, spot, 100, 0, 0.3, 0.04);
    assertThat(call.delta()).isCloseTo(callDelta, within(0.0));
    assertThat(put.delta()).isCloseTo(putDelta, within(0.0));
    for (OptionValuation valuation : new OptionValuation[] {call, put}) {
      assertThat(valuation.gamma()).isCloseTo(0.0, within(0.0));
      assertThat(valuation.theta()).isCloseTo(0.0, within(0.0));
      assertThat(valuation.vega()).isCloseTo(0.0, within(0.0));
    }
  }

  static Stream<Arguments> expiryDeltas() {
    return Stream.of(
        Arguments.of(110.0, 1.0, 0.0),
        Arguments.of(100.0, 0.5, -0.5),
        Arguments.of(90.0, 0.0, -1.0));
  }

  @Test
  void converges_to_intrinsic_as_time_runs_out() {
    assertThat(price(OptionType.CALL, 110, 100, 1e-12, 0.3, 0.04)).isCloseTo(10.0, within(1e-6));
    assertThat(price(OptionType.PUT, 90, 100, 1e-12, 0.3, 0.04)).isCloseTo(10.0, within(1e-6));
  }

  @ParameterizedTest
  @EnumSource(OptionType.class)
  void price_respects_discounted_intrinsic_bounds(OptionType type) {
    for (double years : new double[] {DAY, 30 * DAY, 1, 2}) {
      for (double vol : new double[] {0.05, 0.2, 0.8, 3.0}) {
        for (double rate : new double[] {0, 0.04}) {
          double discountedStrike = 100 * Math.exp(-rate * years);
          for (int i = 0; i <= 200; i++) {
            double spot = 50 + i / 2.0;
            double actual = price(type, spot, 100, years, vol, rate);
            String context = "S=" + spot + " T=" + years + " sigma=" + vol + " r=" + rate;
            if (type == OptionType.CALL) {
              assertThat(actual)
                  .as(context)
                  .isGreaterThanOrEqualTo(Math.max(0, spot - discountedStrike) - TOLERANCE)
                  .isLessThanOrEqualTo(spot + TOLERANCE);
            } else {
              assertThat(actual)
                  .as(context)
                  .isGreaterThanOrEqualTo(Math.max(0, discountedStrike - spot) - TOLERANCE)
                  .isLessThanOrEqualTo(discountedStrike + TOLERANCE);
            }
          }
        }
      }
    }
  }

  @ParameterizedTest
  @EnumSource(OptionType.class)
  void price_is_monotonic_in_spot(OptionType type) {
    double sign = type == OptionType.CALL ? 1 : -1;
    for (double years : new double[] {DAY, 30 * DAY, 1, 2}) {
      for (double vol : new double[] {0.05, 0.2, 0.8, 3.0}) {
        for (double rate : new double[] {0, 0.04}) {
          double previous = price(type, 50, 100, years, vol, rate);
          for (int i = 1; i <= 200; i++) {
            double current = price(type, 50 + i / 2.0, 100, years, vol, rate);
            assertThat(sign * (current - previous))
                .as("S=%s T=%s sigma=%s r=%s", 50 + i / 2.0, years, vol, rate)
                .isGreaterThanOrEqualTo(-1e-12);
            previous = current;
          }
        }
      }
    }
  }

  @ParameterizedTest
  @EnumSource(OptionType.class)
  void greeks_match_finite_differences(OptionType type) {
    double fdTolerance = 1e-4;
    for (double spot : new double[] {80, 100, 125}) {
      for (double years : new double[] {DAY, 30 * DAY, 1, 2}) {
        for (double vol : new double[] {0.1, 0.25, 0.8}) {
          for (double rate : new double[] {0, 0.04}) {
            String context = type + " S=" + spot + " T=" + years + " sigma=" + vol + " r=" + rate;
            OptionValuation actual = value(type, spot, 100, years, vol, rate);
            double base = actual.price();

            double hs = 1e-4 * spot;
            double up = price(type, spot + hs, 100, years, vol, rate);
            double down = price(type, spot - hs, 100, years, vol, rate);
            assertThat(actual.delta())
                .as("delta " + context)
                .isCloseTo((up - down) / (2 * hs), within(fdTolerance));
            assertThat(actual.gamma())
                .as("gamma " + context)
                .isCloseTo((up - 2 * base + down) / (hs * hs), within(fdTolerance));

            double ht = 1e-6;
            double shorter = price(type, spot, 100, years - ht, vol, rate);
            double longer = price(type, spot, 100, years + ht, vol, rate);
            assertThat(actual.theta())
                .as("theta " + context)
                .isCloseTo((shorter - longer) / (2 * ht) / 365.0, within(fdTolerance));

            double hv = 1e-4;
            double volUp = price(type, spot, 100, years, vol + hv, rate);
            double volDown = price(type, spot, 100, years, vol - hv, rate);
            assertThat(actual.vega())
                .as("vega " + context)
                .isCloseTo((volUp - volDown) / (2 * hv) / 100.0, within(fdTolerance));
          }
        }
      }
    }
  }

  @ParameterizedTest
  @MethodSource("invalidParameters")
  void rejects_invalid_parameters(
      double spot, double years, double vol, double rate, double strike, String word) {
    assertThatThrownBy(() -> value(OptionType.CALL, spot, strike, years, vol, rate))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining(word);
  }

  static Stream<Arguments> invalidParameters() {
    double nan = Double.NaN;
    double inf = Double.POSITIVE_INFINITY;
    Stream.Builder<Arguments> cases = Stream.builder();
    for (double vol : new double[] {0, -0.2, nan, inf}) {
      cases.add(Arguments.of(100.0, 1.0, vol, 0.04, 100.0, "volatilidad"));
    }
    cases.add(Arguments.of(100.0, 0.0, 0.0, 0.04, 100.0, "volatilidad"));
    for (double years : new double[] {-1e-9, -1, nan, inf}) {
      cases.add(Arguments.of(100.0, years, 0.2, 0.04, 100.0, "plazo"));
    }
    for (double spot : new double[] {0, -1, nan}) {
      cases.add(Arguments.of(spot, 1.0, 0.2, 0.04, 100.0, "subyacente"));
    }
    for (double strike : new double[] {0, -1, inf}) {
      cases.add(Arguments.of(100.0, 1.0, 0.2, 0.04, strike, "strike"));
    }
    for (double rate : new double[] {nan, Double.NEGATIVE_INFINITY}) {
      cases.add(Arguments.of(100.0, 1.0, 0.2, rate, 100.0, "tipo libre de riesgo"));
    }
    return cases.build();
  }

  @Test
  void rejects_null_type() {
    assertThatThrownBy(() -> BlackScholes.value(null, 100, 100, 1, 0.2, 0.04))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void accepts_negative_risk_free_rate() {
    assertThat(price(OptionType.CALL, 100, 100, 1, 0.2, -0.01)).isPositive();
  }

  @Test
  void default_risk_free_rate_is_four_percent() {
    assertThat(BlackScholes.DEFAULT_RISK_FREE_RATE).isEqualTo(0.04);
  }

  @Test
  void same_input_same_output() {
    assertThat(value(OptionType.PUT, 97, 100, 0.3, 0.25, 0.04))
        .isEqualTo(value(OptionType.PUT, 97, 100, 0.3, 0.25, 0.04));
  }
}
