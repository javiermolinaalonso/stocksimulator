package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.service.exceptions.SimulationLimitExceededException;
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

  @Test
  void accepts_paths_and_days_at_the_limit() {
    SimulationProperties properties = new SimulationProperties(100, 5040);

    assertThatCode(() -> properties.requireWithinLimits(100, 5040)).doesNotThrowAnyException();
  }

  @Test
  void rejects_paths_over_the_limit() {
    SimulationProperties properties = new SimulationProperties(100, 5040);

    assertThatThrownBy(() -> properties.requireWithinLimits(101, 1))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage("paths must be <= 100");
  }

  @Test
  void rejects_days_over_the_limit() {
    SimulationProperties properties = new SimulationProperties(100, 5040);

    assertThatThrownBy(() -> properties.requireWithinLimits(1, 5041))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage("days must be <= 5040");
  }

  @Test
  void checks_paths_before_days() {
    SimulationProperties properties = new SimulationProperties(100, 5040);

    assertThatThrownBy(() -> properties.requireWithinLimits(101, 5041))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage("paths must be <= 100");
  }
}
