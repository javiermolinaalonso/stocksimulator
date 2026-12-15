package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OptionSpreadTest {

  private static final double TOLERANCE = 1e-12;
  private static final double SPOT = 100;
  private static final double[] MIDS = {0, 1e-9, 0.003, 0.2, 1, 10, 500};
  private static final double[] DISTANCES = {-5, -1, 0, 0.5, 1, 3, 10, 40};

  private final OptionSpread spread = new OptionSpread(OptionSpreadParameters.standard());

  @ParameterizedTest
  @CsvSource({
    "10, 0, 9.9, 10.1",
    "10, 2, 8.9, 11.1",
    "10, -1, 9.9, 10.1",
    "0.2, 0, 0.195, 0.205",
    "0.003, 0, 0, 0.008",
    "0, 3, 0, 0.005",
    "1, 20, 0, 2.01"
  })
  void quotes_reference_values(double mid, double z, double bid, double ask) {
    BidAsk quote = spread.around(mid, SPOT, z);

    assertThat(quote.bid()).isCloseTo(bid, within(TOLERANCE));
    assertThat(quote.ask()).isCloseTo(ask, within(TOLERANCE));
  }

  @Test
  void bid_never_above_mid_nor_below_zero() {
    for (double mid : MIDS) {
      for (double z : DISTANCES) {
        BidAsk quote = spread.around(mid, SPOT, z);

        assertThat(quote.bid()).as("bid mid=%s z=%s", mid, z).isBetween(0.0, mid);
        assertThat(quote.ask()).as("ask mid=%s z=%s", mid, z).isGreaterThanOrEqualTo(mid);
      }
    }
  }

  @Test
  void relative_spread_grows_out_of_the_money() {
    double previous = -1;
    for (int i = 0; i <= 150; i++) {
      double z = i * 0.1;
      double mid = 10 * Math.exp(-z);
      BidAsk quote = spread.around(mid, SPOT, z);
      double relative = (quote.ask() - quote.bid()) / mid;

      assertThat(relative).as("z=%s", z).isGreaterThan(previous);
      previous = relative;
    }
  }

  @Test
  void relative_spread_grows_with_distance_at_fixed_mid() {
    double previous = -1;
    for (int i = 0; i <= 100; i++) {
      double z = i * 0.1;
      BidAsk quote = spread.around(10, SPOT, z);
      double relative = (quote.ask() - quote.bid()) / 10;

      assertThat(relative).as("z=%s", z).isGreaterThan(previous);
      previous = relative;
    }
  }

  @Test
  void scales_with_the_spot() {
    for (double z : DISTANCES) {
      BidAsk base = spread.around(10, 100, z);
      BidAsk scaled = spread.around(100, 1000, z);

      assertThat(scaled.bid()).isCloseTo(10 * base.bid(), within(TOLERANCE * 10 * base.bid()));
      assertThat(scaled.ask()).isCloseTo(10 * base.ask(), within(TOLERANCE * 10 * base.ask()));
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, Double.NaN})
  void rejects_invalid_mid(double mid) {
    assertThatThrownBy(() -> spread.around(mid, SPOT, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_distance(double z) {
    assertThatThrownBy(() -> spread.around(10, SPOT, z))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_a_non_finite_spot(double spot) {
    assertThatThrownBy(() -> spread.around(1.0, spot, 0.5))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
