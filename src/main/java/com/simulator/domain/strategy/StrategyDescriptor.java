package com.simulator.domain.strategy;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record StrategyDescriptor(String id, String name, List<ParameterSpec> parameters) {

  public StrategyDescriptor {
    if (Objects.requireNonNull(id, "id").isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (Objects.requireNonNull(name, "name").isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
    parameters = List.copyOf(parameters);
    Set<String> names = new HashSet<>();
    for (ParameterSpec parameter : parameters) {
      if (!names.add(parameter.name())) {
        throw new IllegalArgumentException("duplicated parameter: " + parameter.name());
      }
    }
  }
}
