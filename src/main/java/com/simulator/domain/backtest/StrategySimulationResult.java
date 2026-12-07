package com.simulator.domain.backtest;

import java.util.List;

public record StrategySimulationResult(
    List<ScenarioOutcome> scenarios, StrategySimulationSummary summary) {

  public StrategySimulationResult {
    scenarios = List.copyOf(scenarios);
  }
}
