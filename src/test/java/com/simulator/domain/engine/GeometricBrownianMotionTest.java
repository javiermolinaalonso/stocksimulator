package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.support.FixedRandom;
import org.junit.jupiter.api.Test;

class GeometricBrownianMotionTest {

  private static final double DRIFT = 0.08;
  private static final double VOLATILITY = 0.25;
  private static final double TOLERANCE = 1e-12;

  @Test
  void defaults_to_252_trading_days_per_year() {
    assertThat(new GeometricBrownianMotion(DRIFT, VOLATILITY).tradingDaysPerYear()).isEqualTo(252);
  }

  @Test
  void daily_log_volatility_scales_by_the_square_root_of_252_days() {
    assertThat(new GeometricBrownianMotion(DRIFT, VOLATILITY).dailyLogVolatility())
        .isEqualTo(VOLATILITY / Math.sqrt(252));
  }

  @Test
  void daily_log_volatility_uses_the_configured_trading_days() {
    assertThat(new GeometricBrownianMotion(DRIFT, VOLATILITY, 100).dailyLogVolatility())
        .isEqualTo(VOLATILITY / Math.sqrt(100));
  }

  @Test
  void daily_log_volatility_is_zero_without_volatility() {
    assertThat(new GeometricBrownianMotion(DRIFT, 0.0).dailyLogVolatility()).isZero();
  }

  @Test
  void rejects_non_finite_drift() {
    assertThatThrownBy(() -> new GeometricBrownianMotion(Double.NaN, VOLATILITY))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("annualDrift");
  }

  @Test
  void rejects_negative_volatility() {
    assertThatThrownBy(() -> new GeometricBrownianMotion(DRIFT, -0.1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("annualVolatility");
  }

  @Test
  void rejects_non_finite_volatility() {
    assertThatThrownBy(() -> new GeometricBrownianMotion(DRIFT, Double.NaN))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("annualVolatility");
  }

  @Test
  void rejects_non_positive_trading_days() {
    assertThatThrownBy(() -> new GeometricBrownianMotion(DRIFT, VOLATILITY, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("tradingDaysPerYear");
  }

  @Test
  void returns_only_drift_when_the_gaussian_is_zero() {
    GeometricBrownianMotion process = new GeometricBrownianMotion(DRIFT, VOLATILITY);

    double logReturn = process.logReturn(0.5, new FixedRandom(0.0));

    assertThat(logReturn)
        .isCloseTo((DRIFT - 0.5 * VOLATILITY * VOLATILITY) * 0.5 / 252, within(TOLERANCE));
  }

  @Test
  void adds_diffusion_scaled_by_the_gaussian() {
    GeometricBrownianMotion process = new GeometricBrownianMotion(DRIFT, VOLATILITY, 100);

    double logReturn = process.logReturn(1.0, new FixedRandom(1.0));

    double expected = (DRIFT - 0.5 * VOLATILITY * VOLATILITY) / 100 + VOLATILITY / 10;
    assertThat(logReturn).isCloseTo(expected, within(TOLERANCE));
  }

  @Test
  void annual_drift_recovers_the_mean_log_return() {
    double meanDailyLogReturn = 0.0005;

    double drift = GeometricBrownianMotion.annualDrift(meanDailyLogReturn, VOLATILITY);

    assertThat(drift).isCloseTo(0.15725, within(TOLERANCE));
    assertThat(new GeometricBrownianMotion(drift, VOLATILITY).logReturn(1, new FixedRandom(0.0)))
        .isCloseTo(meanDailyLogReturn, within(1e-15));
  }

  @Test
  void accepts_a_full_day_fraction() {
    GeometricBrownianMotion process = new GeometricBrownianMotion(DRIFT, VOLATILITY);

    assertThat(process.logReturn(1.0, new FixedRandom(0.0))).isFinite();
  }

  @Test
  void rejects_zero_day_fraction() {
    assertThatThrownBy(() ->
            new GeometricBrownianMotion(DRIFT, VOLATILITY).logReturn(0.0, new FixedRandom(0.0)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dayFraction");
  }

  @Test
  void rejects_day_fraction_above_one() {
    assertThatThrownBy(() ->
            new GeometricBrownianMotion(DRIFT, VOLATILITY).logReturn(1.5, new FixedRandom(0.0)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dayFraction");
  }

  @Test
  void rejects_not_a_number_day_fraction() {
    assertThatThrownBy(() ->
            new GeometricBrownianMotion(DRIFT, VOLATILITY)
                .logReturn(Double.NaN, new FixedRandom(0.0)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dayFraction");
  }
}
