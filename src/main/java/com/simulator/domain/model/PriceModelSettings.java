package com.simulator.domain.model;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Modelo elegido y todos sus parámetros ya validados, en texto canónico, más el perfil de activo
 * del que salen si alguno. Son tipos del JDK para que {@code domain.model} no dependa de {@code
 * domain.engine} ni de {@code domain.strategy}.
 */
public record PriceModelSettings(
    String modelId, Map<String, String> parameters, String assetProfileId) {

  public PriceModelSettings {
    if (Objects.requireNonNull(modelId, "modelId").isBlank()) {
      throw new IllegalArgumentException("modelId must not be blank");
    }
    if (assetProfileId != null && assetProfileId.isBlank()) {
      throw new IllegalArgumentException("assetProfileId must not be blank");
    }
    parameters = Map.copyOf(parameters);
  }

  public PriceModelSettings(String modelId, Map<String, String> parameters) {
    this(modelId, parameters, null);
  }

  public Optional<String> assetProfile() {
    return Optional.ofNullable(assetProfileId);
  }

  public PriceModelSettings withAssetProfile(String profileId) {
    return new PriceModelSettings(modelId, parameters, profileId);
  }
}
