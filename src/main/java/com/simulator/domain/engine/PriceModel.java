package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.ParameterSpec;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.LinkedHashMap;
import java.util.Map;

/** Modelo del catálogo: sin estado y compartido; el estado de cada camino lo crea startPath. */
public interface PriceModel {

  StrategyDescriptor descriptor();

  PriceProcess startPath(StrategyParameters parameters);

  double referenceAnnualVolatility(StrategyParameters parameters);

  default PriceModelSettings settings(Map<String, String> raw) {
    StrategyDescriptor descriptor = descriptor();
    // Valida rangos y rechaza nombres desconocidos; el texto canónico sale de resolver cada spec.
    StrategyParameters.resolve(descriptor, raw);
    Map<String, String> canonical = new LinkedHashMap<>();
    for (ParameterSpec spec : descriptor.parameters()) {
      canonical.put(spec.name(), String.valueOf(spec.resolve(raw.get(spec.name()))));
    }
    return new PriceModelSettings(descriptor.id(), canonical);
  }
}
