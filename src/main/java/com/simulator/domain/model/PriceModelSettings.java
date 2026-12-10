package com.simulator.domain.model;

import java.util.Map;
import java.util.Objects;

/**
 * Modelo elegido y todos sus parámetros ya validados, en texto canónico. Son tipos del JDK para que
 * {@code domain.model} no dependa de {@code domain.engine} ni de {@code domain.strategy}.
 */
public record PriceModelSettings(String modelId, Map<String, String> parameters) {

  public PriceModelSettings {
    if (Objects.requireNonNull(modelId, "modelId").isBlank()) {
      throw new IllegalArgumentException("modelId must not be blank");
    }
    parameters = Map.copyOf(parameters);
  }
}
