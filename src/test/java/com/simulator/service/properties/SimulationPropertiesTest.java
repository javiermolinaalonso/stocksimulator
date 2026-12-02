package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SimulationPropertiesTest {

  @Test
  void keeps_valid_limits() {
    SimulationProperties properties = new SimulationProperties(100, 5040);

    assertThat(properties.maxPaths()).isEqualTo(100);
    assertThat(properties.maxDays()).isEqualTo(5040);
  }

  @Test
  void rejects_non_positive_max_paths() {
    assertThatThrownBy(() -> new SimulationProperties(0, 5040))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("maxPaths");
  }

  @Test
  void rejects_non_positive_max_days() {
    assertThatThrownBy(() -> new SimulationProperties(100, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("maxDays");
  }
}
