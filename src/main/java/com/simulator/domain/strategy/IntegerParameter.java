package com.simulator.domain.strategy;

public record IntegerParameter(String name, String label, int defaultValue, int min, int max)
    implements ParameterSpec {

  public IntegerParameter {
    if (defaultValue < min || defaultValue > max) {
      throw new IllegalArgumentException("defaultValue must be within [min, max]");
    }
  }

  @Override
  public Integer resolve(String raw) {
    if (raw == null) {
      return defaultValue;
    }
    int value = parse(raw);
    if (value < min || value > max) {
      throw new InvalidStrategyParameterException(name, "Debe estar entre " + min + " y " + max);
    }
    return value;
  }

  private int parse(String raw) {
    try {
      return Integer.parseInt(raw.strip());
    } catch (NumberFormatException e) {
      throw new InvalidStrategyParameterException(name, "Debe ser un número entero");
    }
  }
}
