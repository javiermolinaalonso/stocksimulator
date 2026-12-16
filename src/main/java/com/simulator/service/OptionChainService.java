package com.simulator.service;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.option.ScheduledEventMove;
import com.simulator.service.exceptions.InvalidOptionChainRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.properties.OptionChainProperties;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

public class OptionChainService {

  @FunctionalInterface
  private interface ChainAt {
    OptionChain at(
        UUID assetId, SimulatedPath path, int sessionIndex, List<ScheduledEventMove> events);
  }

  private final SimulationService simulations;
  private final OptionChains chains;
  private final OptionChainProperties properties;
  private final Function<SimulationResult, List<ScheduledEventMove>> eventsOf;

  public OptionChainService(
      SimulationService simulations,
      OptionChains chains,
      OptionChainProperties properties,
      ScheduledEventService events) {
    this(simulations, chains, properties, asset -> events.calendarOf(asset).moves());
  }

  // Transitorio: OptionWiring sigue construyendo el servicio sin calendario hasta que #272 lo
  // cablee; lo retira #274.
  public OptionChainService(
      SimulationService simulations, OptionChains chains, OptionChainProperties properties) {
    this(simulations, chains, properties, asset -> List.of());
  }

  private OptionChainService(
      SimulationService simulations,
      OptionChains chains,
      OptionChainProperties properties,
      Function<SimulationResult, List<ScheduledEventMove>> eventsOf) {
    this.simulations = simulations;
    this.chains = chains;
    this.properties = properties;
    this.eventsOf = eventsOf;
  }

  public OptionChainReport chain(UUID simulationId, int pathIndex, LocalDate session) {
    return report(
        simulationId,
        pathIndex,
        session,
        (assetId, path, index, events) ->
            chains.at(assetId, path, index, properties.riskFreeRate(), events));
  }

  public OptionChainReport chain(
      UUID simulationId, int pathIndex, LocalDate session, LocalDate expiry) {
    return report(
        simulationId,
        pathIndex,
        session,
        (assetId, path, index, events) ->
            chains.at(assetId, path, index, properties.riskFreeRate(), expiry, events));
  }

  private OptionChainReport report(
      UUID simulationId, int pathIndex, LocalDate session, ChainAt chainAt) {
    SimulationResult simulation = simulations.findById(simulationId);
    if (pathIndex < 0 || pathIndex >= simulation.paths().size()) {
      throw new ScenarioNotFoundException(pathIndex);
    }
    SimulatedPath path = simulation.paths().get(pathIndex);
    int sessionIndex = sessionIndex(path.candles(), session);
    requireHistory(path.candles(), sessionIndex);
    return new OptionChainReport(
        simulationId,
        simulation.config().ticker(),
        pathIndex,
        chainAt.at(simulation.id(), path, sessionIndex, eventsOf.apply(simulation)));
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

  private static void requireHistory(List<Candle> candles, int sessionIndex) {
    int history = CandleVolatility.HISTORY_SESSIONS;
    if (sessionIndex >= history) {
      return;
    }
    String message =
        candles.size() > history
            ? ("La sesión %s no tiene historia suficiente: la cadena de opciones necesita %d"
                    + " sesiones previas. Elige una sesión desde el %s.")
                .formatted(candles.get(sessionIndex).date(), history, candles.get(history).date())
            : ("Esta acción tiene %d sesiones y la cadena de opciones necesita %d sesiones previas"
                    + " a la sesión elegida.")
                .formatted(candles.size(), history);
    throw new InvalidOptionChainRequestException("session", message);
  }
}
