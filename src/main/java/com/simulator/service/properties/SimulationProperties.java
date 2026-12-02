package com.simulator.service.properties;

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
}
