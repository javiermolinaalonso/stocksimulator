package com.simulator.service;

import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.statistics.facts.StylizedFacts;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class StatisticsService {

  private final SimulationService simulations;

  public StatisticsService(SimulationService simulations) {
    this.simulations = simulations;
  }

  public StatisticsReport report(UUID simulationId, int pathIndex) {
    SimulationResult simulation = simulations.findById(simulationId);
    List<SimulatedPath> paths = simulation.paths();
    if (pathIndex < 0 || pathIndex >= paths.size()) {
      throw new ScenarioNotFoundException(pathIndex);
    }
    StylizedFacts facts = StylizedFacts.of(List.of(paths.get(pathIndex).candles()));
    return new StatisticsReport(simulation, pathIndex, facts);
  }

  public StatisticsReport meanReport(UUID simulationId) {
    SimulationResult simulation = simulations.findById(simulationId);
    StylizedFacts facts =
        StylizedFacts.of(simulation.paths().stream().map(SimulatedPath::candles).toList());
    return new StatisticsReport(simulation, null, facts);
  }
}
