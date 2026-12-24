package com.simulator.domain.forecast.walkforward;

import java.util.List;
import java.util.Objects;

public record WalkForwardRun<R>(List<R> results, Exclusions exclusions) {

  public WalkForwardRun {
    results = List.copyOf(results);
    Objects.requireNonNull(exclusions, "exclusions");
  }
}
