package com.simulator.domain.rates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class RateSeriesTest {

  private static final double TOLERANCE = 1e-15;

  @ParameterizedTest
  @CsvSource({"42.72, 0.04354889381879181833", "50.00, 0.05101753035441984466", "0.0, 0.0"})
  void irx_quote_converts_from_bank_discount_to_continuous_rate(double quote, double expected) {
    assertThat(RateSeries.IRX.continuousRate(quote)).isCloseTo(expected, within(TOLERANCE));
  }

  @ParameterizedTest
  @CsvSource({"46.73, 0.04619243415525643296", "50.00, 0.04938522518074300202", "0.0, 0.0"})
  void fvx_quote_converts_from_semiannual_yield_to_continuous_rate(double quote, double expected) {
    assertThat(RateSeries.FVX.continuousRate(quote)).isCloseTo(expected, within(TOLERANCE));
  }

  @ParameterizedTest
  @EnumSource(RateSeries.class)
  void continuous_rate_increases_with_the_quote(RateSeries series) {
    assertThat(series.continuousRate(10)).isLessThan(series.continuousRate(20));
    assertThat(series.continuousRate(20)).isLessThan(series.continuousRate(40));
    assertThat(series.continuousRate(40)).isLessThan(series.continuousRate(80));
  }

  @ParameterizedTest
  @EnumSource(RateSeries.class)
  void small_negative_quotes_are_allowed(RateSeries series) {
    double rate = series.continuousRate(-0.5);
    assertThat(Double.isFinite(rate)).isTrue();
    assertThat(rate).isNegative();
  }

  @ParameterizedTest
  @EnumSource(RateSeries.class)
  void rejects_non_finite_quotes(RateSeries series) {
    for (double quote :
        new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      assertThatThrownBy(() -> series.continuousRate(quote))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {360000.0 / 91, 5000.0})
  void rejects_irx_quotes_without_a_positive_price(double quote) {
    assertThatThrownBy(() -> RateSeries.IRX.continuousRate(quote))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-2000.0, -3000.0})
  void rejects_fvx_quotes_without_a_positive_growth_factor(double quote) {
    assertThatThrownBy(() -> RateSeries.FVX.continuousRate(quote))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void tenors_in_years() {
    assertThat(RateSeries.IRX.tenorYears()).isEqualTo(91.0 / 365);
    assertThat(RateSeries.FVX.tenorYears()).isEqualTo(5.0);
  }

  @Test
  void point_builds_the_converted_point() {
    LocalDate date = LocalDate.of(2026, 12, 15);
    assertThat(RateSeries.IRX.point(date, 42.72))
        .isEqualTo(new RatePoint(date, RateSeries.IRX, RateSeries.IRX.continuousRate(42.72)));
  }
}
