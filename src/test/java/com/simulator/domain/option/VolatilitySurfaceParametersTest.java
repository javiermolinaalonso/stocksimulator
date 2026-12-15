package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VolatilitySurfaceParametersTest {

  @Test
  void accepts_valid_parameters() {
    var parameters = new VolatilitySurfaceParameters(0.02, 0.15, 5);

    assertThat(parameters.volatilityRiskPremium()).isEqualTo(0.02);
    assertThat(parameters.skew()).isEqualTo(0.15);
    assertThat(parameters.meanReversionSpeed()).isEqualTo(5);
  }

  @Test
  void accepts_zero_premium_and_skew_with_tiny_positive_speed() {
    assertThat(new VolatilitySurfaceParameters(0, 0, 1e-9).meanReversionSpeed()).isEqualTo(1e-9);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_premium(double premium) {
    assertThatThrownBy(() -> new VolatilitySurfaceParameters(premium, 0.1, 5))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_skew(double skew) {
    assertThatThrownBy(() -> new VolatilitySurfaceParameters(0.02, skew, 5))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_mean_reversion_speed(double speed) {
    assertThatThrownBy(() -> new VolatilitySurfaceParameters(0.02, 0.1, speed))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
