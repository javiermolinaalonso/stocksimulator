package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.EquitySurfaceProfile;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OptionSurfacePropertiesTest {

  @Test
  void defaults_to_the_standard_profile() {
    assertThat(new OptionSurfaceProperties(null, null, null, null, null).profile())
        .isEqualTo(EquitySurfaceProfile.standard());
  }

  static Stream<Arguments> overrides() {
    return Stream.of(
        Arguments.of(
            new OptionSurfaceProperties(0.05, null, null, null, null),
            new EquitySurfaceProfile(0.05, 5.0, 0.0, 0.30, 0.0)),
        Arguments.of(
            new OptionSurfaceProperties(null, 8.0, null, null, null),
            new EquitySurfaceProfile(0.02, 8.0, 0.0, 0.30, 0.0)),
        Arguments.of(
            new OptionSurfaceProperties(null, null, 0.05, null, null),
            new EquitySurfaceProfile(0.02, 5.0, 0.05, 0.30, 0.0)),
        Arguments.of(
            new OptionSurfaceProperties(null, null, null, 0.25, null),
            new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.25, 0.0)));
  }

  @ParameterizedTest
  @MethodSource("overrides")
  void keeps_each_configured_value(
      OptionSurfaceProperties properties, EquitySurfaceProfile expected) {
    assertThat(properties.profile()).isEqualTo(expected);
  }

  @Test
  void rejects_an_invalid_profile() {
    assertThatThrownBy(() -> new OptionSurfaceProperties(null, 0.0, 0.4, null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void dividend_defaults_to_zero() {
    assertThat(new OptionSurfaceProperties(null, null, null, null, null).profile().dividendYield())
        .isEqualTo(0.0);
  }

  @Test
  void binds_the_dividend_yield() {
    assertThat(new OptionSurfaceProperties(null, null, null, null, 0.013).profile())
        .isEqualTo(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.013));
  }

  @Test
  void rejects_a_negative_dividend_yield() {
    assertThatThrownBy(() -> new OptionSurfaceProperties(null, null, null, null, -0.001))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
