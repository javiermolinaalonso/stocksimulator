package com.simulator.domain.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PriceDistributionTest {

  // Solo absorbe el redondeo de la posición (n − 1)·p y de la interpolación lineal.
  private static final double ROUNDING = 1e-12;

  private static double[] oneTo101() {
    return IntStream.rangeClosed(1, 101).asDoubleStream().toArray();
  }

  private static void assertInterval(PriceInterval interval, double lower, double upper) {
    assertThat(interval.lower()).isCloseTo(lower, within(ROUNDING));
    assertThat(interval.upper()).isCloseTo(upper, within(ROUNDING));
  }

  @Test
  void interval_goes_from_the_lower_to_the_upper_percentile() {
    PriceDistribution distribution = PriceDistribution.of(oneTo101());

    assertInterval(distribution.interval(50), 26, 76);
    assertInterval(distribution.interval(90), 6, 96);
    assertThat(distribution.percentile(0.5)).isCloseTo(51, within(ROUNDING));
  }

  @Test
  void input_order_does_not_matter() {
    double[] descending = IntStream.rangeClosed(1, 101).mapToDouble(i -> 102 - i).toArray();

    PriceDistribution distribution = PriceDistribution.of(descending);

    assertInterval(distribution.interval(50), 26, 76);
    assertInterval(distribution.interval(90), 6, 96);
  }

  @Test
  void later_changes_to_the_input_array_do_not_affect_it() {
    double[] prices = oneTo101();
    PriceDistribution distribution = PriceDistribution.of(prices);

    Arrays.fill(prices, 500.0);

    assertInterval(distribution.interval(50), 26, 76);
    assertInterval(distribution.interval(90), 6, 96);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0})
  void rejects_non_finite_or_non_positive_prices(double price) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> PriceDistribution.of(new double[] {100.0, price, 101.0}));
  }

  @Test
  void rejects_empty_prices() {
    assertThatIllegalArgumentException().isThrownBy(() -> PriceDistribution.of(new double[0]));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 100})
  void rejects_a_coverage_outside_1_to_99(int coveragePercent) {
    PriceDistribution distribution = PriceDistribution.of(oneTo101());

    assertThatIllegalArgumentException().isThrownBy(() -> distribution.interval(coveragePercent));
  }

  // Percentiles 49,5–50,5 y 0,5–99,5 sobre las posiciones 0..100.
  @ParameterizedTest
  @CsvSource({"1, 50.5, 51.5", "99, 1.5, 100.5"})
  void accepts_the_coverage_limits(int coveragePercent, double lower, double upper) {
    assertInterval(PriceDistribution.of(oneTo101()).interval(coveragePercent), lower, upper);
  }

  @ParameterizedTest
  @CsvSource({"2.0, 1.0", "NaN, 1.0", "1.0, NaN"})
  void interval_rejects_unordered_or_nan_bounds(double lower, double upper) {
    assertThatIllegalArgumentException().isThrownBy(() -> new PriceInterval(lower, upper));
  }

  @Test
  void interval_accepts_equal_bounds() {
    PriceInterval interval = new PriceInterval(100.0, 100.0);

    assertThat(interval.lower()).isEqualTo(interval.upper());
  }
}
