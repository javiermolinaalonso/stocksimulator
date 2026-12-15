package com.simulator.service;

import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PathWithVolatility;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChains;
import com.simulator.service.exceptions.InvalidOptionChainRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.properties.OptionChainProperties;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

public class OptionChainService {

  @FunctionalInterface
  private interface ChainAt {
    OptionChain at(SimulationConfig config, PathWithVolatility trace, int sessionIndex);
  }

  private final SimulationService simulations;
  private final SimulationEngine engine;
  private final OptionChains chains;
  private final OptionChainProperties properties;

  public OptionChainService(
      SimulationService simulations,
      SimulationEngine engine,
      OptionChains chains,
      OptionChainProperties properties) {
    this.simulations = simulations;
    this.engine = engine;
    this.chains = chains;
    this.properties = properties;
  }

  public OptionChainReport chain(UUID simulationId, int pathIndex, LocalDate session) {
    return report(
        simulationId,
        pathIndex,
        session,
        (config, trace, index) -> chains.at(config, trace, index, properties.riskFreeRate()));
  }

  public OptionChainReport chain(
      UUID simulationId, int pathIndex, LocalDate session, LocalDate expiry) {
    return report(
        simulationId,
        pathIndex,
        session,
        (config, trace, index) ->
            chains.at(config, trace, index, properties.riskFreeRate(), expiry));
  }

  // Las comprobaciones baratas van antes de trazar el camino. La traza solo se calcula aquí y no
  // se guarda: la cadena es función pura de la configuración y de la semilla.
  private OptionChainReport report(
      UUID simulationId, int pathIndex, LocalDate session, ChainAt chainAt) {
    SimulationResult simulation = simulations.findById(simulationId);
    if (simulation.origin() instanceof AssetOrigin.Imported imported) {
      // Un ticker real no tiene proceso del modelo: su traza sería sintética y no casaría con sus
      // velas.
      throw new InvalidOptionChainRequestException(
          "simulationId",
          "La cadena de opciones solo existe para acciones simuladas: «%s» es un ticker real."
              .formatted(imported.symbol()));
    }
    if (pathIndex < 0 || pathIndex >= simulation.paths().size()) {
      throw new ScenarioNotFoundException(pathIndex);
    }
    int sessionIndex = sessionIndex(simulation.paths().get(pathIndex).candles(), session);
    SimulationConfig config = simulation.config();
    PathWithVolatility trace = engine.tracePath(config, pathIndex);
    return new OptionChainReport(
        simulationId, config.ticker(), pathIndex, chainAt.at(config, trace, sessionIndex));
  }

  private static int sessionIndex(List<Candle> candles, LocalDate session) {
    return IntStream.range(0, candles.size())
        .filter(index -> candles.get(index).date().equals(session))
        .findFirst()
        .orElseThrow(() ->
            new InvalidOptionChainRequestException(
                "session",
                ("La fecha %s no es una sesión de este escenario: elige un día hábil entre %s"
                        + " y %s.")
                    .formatted(session, candles.getFirst().date(), candles.getLast().date())));
  }
}
