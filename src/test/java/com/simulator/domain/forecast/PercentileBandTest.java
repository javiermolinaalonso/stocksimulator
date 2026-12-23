package com.simulator.domain.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class PercentileBandTest {

  private static final double ROUNDING = 1e-12;

  @Test
  void interpolates_like_percentile_inc() {
    // 37 es coprimo con 101: recorre 1..101 una sola vez cada uno, desordenados.
    double[] values = IntStream.range(0, 101).mapToDouble(i -> (i * 37) % 101 + 1).toArray();
    double[] original = values.clone();

    PercentileBand band = PercentileBand.of(values);

    assertThat(band.p5()).isCloseTo(6, within(ROUNDING));
    assertThat(band.p25()).isCloseTo(26, within(ROUNDING));
    assertThat(band.p50()).isCloseTo(51, within(ROUNDING));
    assertThat(band.p75()).isCloseTo(76, within(ROUNDING));
    assertThat(band.p95()).isCloseTo(96, within(ROUNDING));
    assertThat(values).containsExactly(original);
  }

  @Test
  void equal_values_collapse_the_band() {
    double[] values = new double[10];
    Arrays.fill(values, 0.25);

    assertThat(PercentileBand.of(values))
        .isEqualTo(new PercentileBand(0.25, 0.25, 0.25, 0.25, 0.25));
  }

  static double[][] emptyOrNonFiniteValues() {
    return new double[][] {
      {},
      {Double.NaN},
      {1.0, Double.POSITIVE_INFINITY},
      {Double.NEGATIVE_INFINITY, 1.0},
      {1.0, Double.NaN, 2.0}
    };
  }

  @ParameterizedTest
  @MethodSource("emptyOrNonFiniteValues")
  void rejects_empty_or_non_finite_values(double[] values) {
    assertThatThrownBy(() -> PercentileBand.of(values))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @CsvSource({"2, 1, 3, 4, 5", "1, 3, 2, 4, 5", "1, 2, 4, 3, 5", "1, 2, 3, 5, 4"})
  void rejects_decreasing_percentiles(double p5, double p25, double p50, double p75, double p95) {
    assertThatThrownBy(() -> new PercentileBand(p5, p25, p50, p75, p95))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
