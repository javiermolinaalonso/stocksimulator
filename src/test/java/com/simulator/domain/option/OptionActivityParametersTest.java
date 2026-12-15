package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OptionActivityParametersTest {

  @Test
  void standard_matches_the_documented_table() {
    OptionActivityParameters standard = OptionActivityParameters.standard();

    assertThat(standard.volumeRatio()).isEqualTo(0.005);
    assertThat(standard.openInterestRatio()).isEqualTo(0.02);
    assertThat(standard.distanceDecay()).isEqualTo(0.8);
    assertThat(standard.tenorScaleYears()).isEqualTo(0.25);
    assertThat(standard.noiseVolatility()).isEqualTo(0.5);
  }

  @Test
  void accepts_zero_values_except_tenor_scale() {
    OptionActivityParameters zeros = new OptionActivityParameters(0, 0, 0, 1, 0);

    assertThat(zeros.volumeRatio()).isZero();
    assertThat(zeros.noiseVolatility()).isZero();
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_values(double invalid) {
    assertThatThrownBy(() -> new OptionActivityParameters(invalid, 0.02, 0.8, 0.25, 0.5))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new OptionActivityParameters(0.005, invalid, 0.8, 0.25, 0.5))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new OptionActivityParameters(0.005, 0.02, invalid, 0.25, 0.5))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new OptionActivityParameters(0.005, 0.02, 0.8, 0.25, invalid))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -0.25, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_tenor_scale(double invalid) {
    assertThatThrownBy(() -> new OptionActivityParameters(0.005, 0.02, 0.8, invalid, 0.5))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
