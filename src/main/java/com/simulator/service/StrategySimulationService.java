package com.simulator.service;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestMetrics;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.ScenarioBacktest;
import com.simulator.domain.backtest.ScenarioOutcome;
import com.simulator.domain.backtest.StrategySimulationResult;
import com.simulator.domain.backtest.StrategySimulationSummary;
import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.TradingStrategy;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

@Service
public class StrategySimulationService {

  private final BacktestEngine backtestEngine = new BacktestEngine();
  private final SimulationEngine engine;
  private final StrategyCatalog catalog;
  private final SimulationProperties properties;

  public StrategySimulationService(
      SimulationEngine engine, StrategyCatalog catalog, SimulationProperties properties) {
    this.engine = engine;
    this.catalog = catalog;
    this.properties = properties;
  }

  public StrategySimulationResult run(
      SimulationConfig asset,
      String strategyId,
      Map<String, String> parameters,
      BacktestSettings settings) {
    properties.requireWithinLimits(asset.paths(), asset.days());
    Function<List<Candle>, BacktestResult> backtest = backtest(strategyId, parameters, settings);
    List<ScenarioOutcome> scenarios =
        IntStream.range(0, asset.paths())
            .mapToObj(index -> outcome(asset, index, backtest))
            .toList();
    List<BacktestMetrics> metrics = scenarios.stream().map(ScenarioOutcome::metrics).toList();
    return new StrategySimulationResult(scenarios, StrategySimulationSummary.of(metrics));
  }

  public ScenarioBacktest scenario(
      SimulationConfig asset,
      int index,
      String strategyId,
      Map<String, String> parameters,
      BacktestSettings settings) {
    properties.requireWithinLimits(asset.paths(), asset.days());
    if (index < 0 || index >= asset.paths()) {
      throw new ScenarioNotFoundException(index);
    }
    Function<List<Candle>, BacktestResult> backtest = backtest(strategyId, parameters, settings);
    List<Candle> candles = engine.simulatePath(asset, index).candles();
    return new ScenarioBacktest(index, seedOf(asset, index), candles, backtest.apply(candles));
  }

  private Function<List<Candle>, BacktestResult> backtest(
      String strategyId, Map<String, String> parameters, BacktestSettings settings) {
    TradingStrategy strategy = catalog.find(strategyId);
    StrategyParameters resolved = StrategyParameters.resolve(strategy.descriptor(), parameters);
    return candles -> backtestEngine.run(candles, strategy, resolved, settings);
  }

  // Solo sobreviven las métricas: las velas del escenario se liberan antes de generar el
  // siguiente, así que la memoria queda acotada a un escenario aunque haya 100 × 5040 sesiones.
  private ScenarioOutcome outcome(
      SimulationConfig asset, int index, Function<List<Candle>, BacktestResult> backtest) {
    List<Candle> candles = engine.simulatePath(asset, index).candles();
    return new ScenarioOutcome(
        index, seedOf(asset, index), candles.getLast().close(), backtest.apply(candles).metrics());
  }

  // Misma derivación que usa SimulationEngine (seed + pathIndex); el motor no la expone.
  private static long seedOf(SimulationConfig asset, int index) {
    return asset.seed() + index;
  }
}
