package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OptionSpreadParametersTest {

  @Test
  void standard_matches_the_documented_table() {
    OptionSpreadParameters standard = OptionSpreadParameters.standard();

    assertThat(standard.atTheMoneyHalfSpread()).isEqualTo(0.01);
    assertThat(standard.otmHalfSpreadSlope()).isEqualTo(0.05);
    assertThat(standard.minimumHalfSpreadOfSpot()).isEqualTo(0.00005);
  }

  @Test
  void accepts_zero_values() {
    assertThat(new OptionSpreadParameters(0, 0, 0).otmHalfSpreadSlope()).isZero();
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_values(double invalid) {
    assertThatThrownBy(() -> new OptionSpreadParameters(invalid, 0.05, 0.00005))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new OptionSpreadParameters(0.01, invalid, 0.00005))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new OptionSpreadParameters(0.01, 0.05, invalid))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
