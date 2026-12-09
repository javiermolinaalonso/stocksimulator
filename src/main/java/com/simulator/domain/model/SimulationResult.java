package com.simulator.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record SimulationResult(
    UUID id, SimulationConfig config, List<SimulatedPath> paths, AssetOrigin origin) {

  public SimulationResult {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(config, "config");
    Objects.requireNonNull(paths, "paths");
    Objects.requireNonNull(origin, "origin");
    if (paths.size() != config.paths()) {
      throw new IllegalArgumentException("paths must match config.paths");
    }
    paths = List.copyOf(paths);
  }

  public SimulationResult(UUID id, SimulationConfig config, List<SimulatedPath> paths) {
    this(id, config, paths, AssetOrigin.SIMULATED);
  }
}
