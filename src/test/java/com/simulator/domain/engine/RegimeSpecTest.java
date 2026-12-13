package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RegimeSpecTest {

  @Test
  void keeps_the_raw_table_values() {
    RegimeSpec spec = new RegimeSpec(189, 0.8, 0.4);

    assertThat(spec.meanDurationSessions()).isEqualTo(189);
    assertThat(spec.volatilityLevel()).isEqualTo(0.8);
    assertThat(spec.driftTilt()).isEqualTo(0.4);
  }

  @Test
  void accepts_a_one_session_duration_and_a_negative_tilt() {
    RegimeSpec spec = new RegimeSpec(1, 1.8, -1.2);

    assertThat(spec.meanDurationSessions()).isEqualTo(1);
    assertThat(spec.driftTilt()).isEqualTo(-1.2);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
  void rejects_a_mean_duration_below_one_session(int duration) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RegimeSpec(duration, 1.0, 0.0))
        .withMessageContaining("meanDurationSessions");
  }

  @ParameterizedTest
  @ValueSource(
      doubles = {0.0, -0.5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_a_volatility_level_that_is_not_positive_and_finite(double level) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RegimeSpec(10, level, 0.0))
        .withMessageContaining("volatilityLevel");
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_a_drift_tilt_that_is_not_finite(double tilt) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RegimeSpec(10, 1.0, tilt))
        .withMessageContaining("driftTilt");
  }
}
