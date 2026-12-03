package com.simulator.domain.strategy;

import java.util.List;

public record ChoiceParameter(String name, String label, String defaultValue, List<String> options)
    implements ParameterSpec {

  public ChoiceParameter {
    options = List.copyOf(options);
    if (!options.contains(defaultValue)) {
      throw new IllegalArgumentException("options must contain defaultValue");
    }
  }

  @Override
  public String resolve(String raw) {
    if (raw == null) {
      return defaultValue;
    }
    String value = raw.strip();
    if (!options.contains(value)) {
      throw new InvalidStrategyParameterException(
          name, "Valor no permitido. Opciones: " + String.join(", ", options));
    }
    return value;
  }
}
