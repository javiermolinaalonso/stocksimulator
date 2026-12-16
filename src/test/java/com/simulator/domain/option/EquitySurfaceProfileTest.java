package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class EquitySurfaceProfileTest {

  private static final double TOLERANCE = 1e-12;

  @Test
  void standard_has_no_dividend() {
    assertThat(EquitySurfaceProfile.standard())
        .isEqualTo(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.0));
  }

  @ParameterizedTest
  @CsvSource({
    "1.15, 0.15",
    "1.0, 0.0",
    "0.7, 0.0",
    "0.0, 0.0",
    "1.30, 0.30",
    "2.0, 0.30",
    "Infinity, 0.30"
  })
  void skew_is_the_bounded_excess_of_the_semideviation_ratio(double ratio, double expectedSkew) {
    assertThat(EquitySurfaceProfile.standard().parametersFor(ratio).skew())
        .isCloseTo(expectedSkew, within(TOLERANCE));
  }

  @ParameterizedTest
  @CsvSource({"1.0, 0.05", "1.1, 0.10", "3.0, 0.20"})
  void custom_bounds_clamp_the_skew(double ratio, double expectedSkew) {
    assertThat(new EquitySurfaceProfile(0.02, 5.0, 0.05, 0.20, 0.0).parametersFor(ratio).skew())
        .isCloseTo(expectedSkew, within(TOLERANCE));
  }

  @Test
  void passes_premium_and_mean_reversion_through() {
    VolatilitySurfaceParameters parameters =
        new EquitySurfaceProfile(0.03, 7.5, 0.0, 0.30, 0.0).parametersFor(1.1);

    assertThat(parameters.volatilityRiskPremium()).isEqualTo(0.03);
    assertThat(parameters.meanReversionSpeed()).isEqualTo(7.5);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_an_invalid_premium(double premium) {
    assertThatThrownBy(() -> new EquitySurfaceProfile(premium, 5.0, 0.0, 0.30, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_an_invalid_mean_reversion_speed(double speed) {
    assertThatThrownBy(() -> new EquitySurfaceProfile(0.02, speed, 0.0, 0.30, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN})
  void rejects_an_invalid_min_skew(double minSkew) {
    assertThatThrownBy(() -> new EquitySurfaceProfile(0.02, 5.0, minSkew, 0.30, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_an_invalid_max_skew(double maxSkew) {
    assertThatThrownBy(() -> new EquitySurfaceProfile(0.02, 5.0, 0.2, maxSkew, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, -0.1})
  void rejects_an_invalid_ratio(double ratio) {
    EquitySurfaceProfile profile = EquitySurfaceProfile.standard();

    assertThatThrownBy(() -> profile.parametersFor(ratio))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0, 0.013, 0.05})
  void accepts_a_dividend_yield(double dividendYield) {
    assertThat(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, dividendYield).dividendYield())
        .isEqualTo(dividendYield);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.001, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_an_invalid_dividend_yield(double dividendYield) {
    assertThatThrownBy(() -> new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, dividendYield))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("El dividendo continuo");
  }

  @Test
  void dividend_does_not_change_the_surface_parameters() {
    assertThat(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.02).parametersFor(1.3))
        .isEqualTo(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.0).parametersFor(1.3));
  }
}
