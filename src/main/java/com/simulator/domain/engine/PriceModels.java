package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Registro de modelos por id, en orden de registro; el primero es el predeterminado. */
public final class PriceModels {

  private final Map<String, PriceModel> byId;
  private final List<AssetProfile> profiles;

  public PriceModels(List<PriceModel> models) {
    this(models, List.of());
  }

  public PriceModels(List<PriceModel> models, List<AssetProfile> profiles) {
    if (models.isEmpty()) {
      throw new IllegalArgumentException("models must not be empty");
    }
    Map<String, PriceModel> registered = new LinkedHashMap<>();
    for (PriceModel model : models) {
      String id = model.descriptor().id();
      if (registered.putIfAbsent(id, model) != null) {
        throw new IllegalArgumentException("duplicated model: " + id);
      }
    }
    this.byId = registered;
    this.profiles = List.copyOf(profiles);
  }

  public static PriceModels standard() {
    return new PriceModels(
        List.of(new GeometricBrownianMotionModel(), new GjrGarchModel()),
        AssetProfiles.standard().all());
  }

  public List<StrategyDescriptor> descriptors() {
    return byId.values().stream().map(PriceModel::descriptor).toList();
  }

  public PriceModel find(String modelId) {
    PriceModel model = byId.get(modelId);
    if (model == null) {
      throw new UnknownPriceModelException(modelId);
    }
    return model;
  }

  public PriceModelSettings settings(String modelId, Map<String, String> raw) {
    return tagged(find(modelId), raw);
  }

  public PriceModelSettings defaultSettings() {
    return tagged(byId.values().iterator().next(), Map.of());
  }

  /**
   * Cadena de regímenes de unos ajustes; vacía si no vienen de un perfil. Falla con ajustes
   * construidos a mano cuyo perfil no existe o cuyo modelo no admite regímenes.
   */
  public Optional<MarketRegimeChain> marketRegimes(PriceModelSettings settings) {
    return settings
        .assetProfile()
        .map(profileId -> {
          if (!(find(settings.modelId()) instanceof RegimeAwarePriceModel)) {
            throw new IllegalArgumentException(
                "model does not support regimes: " + settings.modelId());
          }
          return profiles.stream()
              .filter(profile -> profile.id().equals(profileId))
              .findFirst()
              .orElseThrow(
                  () -> new IllegalArgumentException("unknown asset profile: " + profileId))
              .regimes();
        });
  }

  public double referenceAnnualVolatility(PriceModelSettings settings) {
    PriceModel model = find(settings.modelId());
    return model.referenceAnnualVolatility(
        StrategyParameters.resolve(model.descriptor(), settings.parameters()));
  }

  // Parámetros idénticos a los de un perfil significan ese perfil: es la misma regla con la que la
  // pantalla lo muestra seleccionado, así el perfil no tiene que viajar por la API.
  private PriceModelSettings tagged(PriceModel model, Map<String, String> raw) {
    PriceModelSettings settings = model.settings(raw);
    if (!(model instanceof RegimeAwarePriceModel)) {
      return settings;
    }
    return profiles.stream()
        .filter(profile -> model.settings(profile).equals(settings))
        .findFirst()
        .map(profile -> settings.withAssetProfile(profile.id()))
        .orElse(settings);
  }
}
