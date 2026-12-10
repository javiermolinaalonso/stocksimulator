package com.simulator.domain.strategy;

import java.util.HashMap;
import java.util.Map;

public final class StrategyParameters {

  private final Map<String, Object> values;

  private StrategyParameters(Map<String, Object> values) {
    this.values = Map.copyOf(values);
  }

  public static StrategyParameters resolve(StrategyDescriptor descriptor, Map<String, String> raw) {
    Map<String, Object> values = new HashMap<>();
    for (ParameterSpec spec : descriptor.parameters()) {
      values.put(spec.name(), spec.resolve(raw.get(spec.name())));
    }
    for (String name : raw.keySet()) {
      if (!values.containsKey(name)) {
        throw new InvalidStrategyParameterException(name, "Parámetro desconocido");
      }
    }
    return new StrategyParameters(values);
  }

  // Leer un parámetro no declarado o con otro tipo es un fallo de la estrategia, no del usuario.
  public int integer(String name) {
    if (values.get(name) instanceof Integer value) {
      return value;
    }
    throw new IllegalArgumentException("no integer parameter: " + name);
  }

  public double decimal(String name) {
    if (values.get(name) instanceof Double value) {
      return value;
    }
    throw new IllegalArgumentException("no decimal parameter: " + name);
  }

  public String choice(String name) {
    if (values.get(name) instanceof String value) {
      return value;
    }
    throw new IllegalArgumentException("no choice parameter: " + name);
  }
}
