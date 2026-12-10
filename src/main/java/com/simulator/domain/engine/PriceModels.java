package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Registro de modelos por id, en orden de registro; el primero es el predeterminado. */
public final class PriceModels {

  private final Map<String, PriceModel> byId;

  public PriceModels(List<PriceModel> models) {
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
  }

  public static PriceModels standard() {
    return new PriceModels(List.of(new GeometricBrownianMotionModel(), new GjrGarchModel()));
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
    return find(modelId).settings(raw);
  }

  public PriceModelSettings defaultSettings() {
    return byId.values().iterator().next().settings(Map.of());
  }

  public double referenceAnnualVolatility(PriceModelSettings settings) {
    PriceModel model = find(settings.modelId());
    return model.referenceAnnualVolatility(
        StrategyParameters.resolve(model.descriptor(), settings.parameters()));
  }
}
