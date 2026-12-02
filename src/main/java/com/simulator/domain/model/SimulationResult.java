package com.simulator.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record SimulationResult(UUID id, SimulationConfig config, List<SimulatedPath> paths) {

  public SimulationResult {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(config, "config");
    Objects.requireNonNull(paths, "paths");
    if (paths.size() != config.paths()) {
      throw new IllegalArgumentException("paths must match config.paths");
    }
    paths = List.copyOf(paths);
  }
}
