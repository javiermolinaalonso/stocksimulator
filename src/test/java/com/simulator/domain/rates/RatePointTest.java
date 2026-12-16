package com.simulator.domain.rates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RatePointTest {

  private static final LocalDate DATE = LocalDate.of(2026, 12, 15);

  @Test
  void tenor_comes_from_the_series() {
    assertThat(new RatePoint(DATE, RateSeries.FVX, 0.046).tenorYears()).isEqualTo(5.0);
  }

  @Test
  void rejects_null_date_or_series() {
    assertThatThrownBy(() -> new RatePoint(null, RateSeries.IRX, 0.04))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new RatePoint(DATE, null, 0.04))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_rate(double rate) {
    assertThatThrownBy(() -> new RatePoint(DATE, RateSeries.IRX, rate))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void equal_points_are_equal() {
    assertThat(new RatePoint(DATE, RateSeries.IRX, 0.04))
        .isEqualTo(new RatePoint(DATE, RateSeries.IRX, 0.04))
        .hasSameHashCodeAs(new RatePoint(DATE, RateSeries.IRX, 0.04));
  }
}
