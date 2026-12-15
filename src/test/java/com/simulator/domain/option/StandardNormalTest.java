package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StandardNormalTest {

  private static final double CENTRAL_TOLERANCE = 1e-14;
  private static final double TAIL_RELATIVE_TOLERANCE = 1e-9;

  @ParameterizedTest
  @CsvSource({
    "0, 0.5",
    "1, 0.8413447460685429",
    "-1, 0.15865525393145707",
    "1.96, 0.9750021048517795",
    "-1.96, 0.024997895148220435"
  })
  void cdf_matches_reference_values(double x, double expected) {
    assertThat(StandardNormal.cdf(x)).isCloseTo(expected, within(CENTRAL_TOLERANCE));
  }

  @ParameterizedTest
  @CsvSource({"-5, 2.866515718791939e-7", "-10, 7.619853024160527e-24"})
  void cdf_keeps_relative_precision_in_the_tails(double x, double expected) {
    assertThat(StandardNormal.cdf(x))
        .isCloseTo(expected, within(expected * TAIL_RELATIVE_TOLERANCE));
  }

  @Test
  void cdf_saturates_at_the_extremes() {
    assertThat(StandardNormal.cdf(-40)).isBetween(0.0, 1e-300);
    assertThat(StandardNormal.cdf(40)).isEqualTo(1.0);
    assertThat(StandardNormal.cdf(Double.NEGATIVE_INFINITY)).isEqualTo(0.0);
    assertThat(StandardNormal.cdf(Double.POSITIVE_INFINITY)).isEqualTo(1.0);
  }

  @Test
  void cdf_is_symmetric() {
    for (int i = -800; i <= 800; i++) {
      double x = i / 100.0;
      assertThat(StandardNormal.cdf(x) + StandardNormal.cdf(-x))
          .as("x = %s", x)
          .isCloseTo(1.0, within(1e-15));
    }
  }

  @Test
  void cdf_is_non_decreasing() {
    for (int i = -10_000; i < 10_000; i++) {
      double current = StandardNormal.cdf(i / 1000.0);
      double next = StandardNormal.cdf((i + 1) / 1000.0);
      assertThat(next).as("x = %s", i / 1000.0).isGreaterThanOrEqualTo(current - 1e-15);
    }
  }

  @ParameterizedTest
  @CsvSource({"0, 0.3989422804014327", "1, 0.24197072451914337", "-1, 0.24197072451914337"})
  void pdf_matches_reference_values(double x, double expected) {
    assertThat(StandardNormal.pdf(x)).isCloseTo(expected, within(1e-16));
  }

  @ParameterizedTest
  @CsvSource({"-3", "-1", "-0.35", "0", "0.35", "1", "3"})
  void pdf_is_the_derivative_of_cdf(double x) {
    double h = 1e-5;
    double derivative = (StandardNormal.cdf(x + h) - StandardNormal.cdf(x - h)) / (2 * h);
    assertThat(derivative).isCloseTo(StandardNormal.pdf(x), within(1e-9));
  }
}
