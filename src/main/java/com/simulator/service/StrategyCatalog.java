package com.simulator.service;

import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.TradingStrategy;
import com.simulator.service.exceptions.UnknownStrategyException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class StrategyCatalog {

  // LinkedHashMap y no Map.copyOf: el catálogo se expone en el orden de registro.
  private final Map<String, TradingStrategy> strategies;

  public StrategyCatalog(List<TradingStrategy> strategies) {
    Map<String, TradingStrategy> byId = new LinkedHashMap<>();
    for (TradingStrategy strategy : strategies) {
      String id = strategy.descriptor().id();
      if (byId.putIfAbsent(id, strategy) != null) {
        throw new IllegalArgumentException("duplicated strategy id: " + id);
      }
    }
    this.strategies = Collections.unmodifiableMap(byId);
  }

  public List<StrategyDescriptor> descriptors() {
    return strategies.values().stream().map(TradingStrategy::descriptor).toList();
  }

  public TradingStrategy find(String id) {
    TradingStrategy strategy = strategies.get(id);
    if (strategy == null) {
      throw new UnknownStrategyException(id);
    }
    return strategy;
  }
}
