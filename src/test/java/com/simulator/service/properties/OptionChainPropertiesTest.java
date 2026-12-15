package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.BlackScholes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OptionChainPropertiesTest {

  @Test
  void defaults_to_the_domain_risk_free_rate() {
    assertThat(new OptionChainProperties(null).riskFreeRate())
        .isEqualTo(BlackScholes.DEFAULT_RISK_FREE_RATE);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.05, 0, -0.01})
  void keeps_a_configured_rate(double rate) {
    assertThat(new OptionChainProperties(rate).riskFreeRate()).isEqualTo(rate);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_rates(double rate) {
    assertThatThrownBy(() -> new OptionChainProperties(rate))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
