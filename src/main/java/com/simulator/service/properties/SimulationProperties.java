package com.simulator.service.properties;

import com.simulator.service.exceptions.SimulationLimitExceededException;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "simulator.simulation")
public record SimulationProperties(
    @DefaultValue("100") int maxPaths, @DefaultValue("5040") int maxDays) {

  public SimulationProperties {
    if (maxPaths < 1) {
      throw new IllegalArgumentException("maxPaths must be >= 1");
    }
    if (maxDays < 1) {
      throw new IllegalArgumentException("maxDays must be >= 1");
    }
  }

  public void requireWithinLimits(int paths, int days) {
    if (paths > maxPaths) {
      throw new SimulationLimitExceededException("paths must be <= %d".formatted(maxPaths));
    }
    if (days > maxDays) {
      throw new SimulationLimitExceededException("days must be <= %d".formatted(maxDays));
    }
  }
}
