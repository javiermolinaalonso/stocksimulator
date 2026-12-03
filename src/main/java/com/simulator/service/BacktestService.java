package com.simulator.service;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.TradingStrategy;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BacktestService {

  private final BacktestEngine engine = new BacktestEngine();
  private final SimulationService simulations;
  private final StrategyCatalog catalog;

  public BacktestService(SimulationService simulations, StrategyCatalog catalog) {
    this.simulations = simulations;
    this.catalog = catalog;
  }

  public BacktestResult run(
      UUID simulationId,
      int pathIndex,
      String strategyId,
      Map<String, String> parameters,
      BacktestSettings settings) {
    List<SimulatedPath> paths = simulations.findById(simulationId).paths();
    if (pathIndex < 0 || pathIndex >= paths.size()) {
      throw new ScenarioNotFoundException(pathIndex);
    }
    TradingStrategy strategy = catalog.find(strategyId);
    StrategyParameters resolved = StrategyParameters.resolve(strategy.descriptor(), parameters);
    return engine.run(paths.get(pathIndex).candles(), strategy, resolved, settings);
  }
}
