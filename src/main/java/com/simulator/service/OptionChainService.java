package com.simulator.service;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.option.ScheduledEventMove;
import com.simulator.domain.rates.RateCurve;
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
        UUID assetId,
        SimulatedPath path,
        int sessionIndex,
        RateCurve rates,
        List<ScheduledEventMove> events);
  }

  private final SimulationService simulations;
  private final OptionChains chains;
  private final Function<LocalDate, RateCurve> ratesOf;
  private final ScheduledEventService events;

  public OptionChainService(
      SimulationService simulations,
      OptionChains chains,
      RateCurveService rates,
      ScheduledEventService events) {
    this(simulations, chains, rates::at, events);
  }

  // Transitorio: lo retira la tarea posterior al cableado de RateCurveService en OptionWiring.
  public OptionChainService(
      SimulationService simulations,
      OptionChains chains,
      OptionChainProperties properties,
      ScheduledEventService events) {
    this(simulations, chains, session -> RateCurve.flat(properties.riskFreeRate()), events);
  }

  private OptionChainService(
      SimulationService simulations,
      OptionChains chains,
      Function<LocalDate, RateCurve> ratesOf,
      ScheduledEventService events) {
    this.simulations = simulations;
    this.chains = chains;
    this.ratesOf = ratesOf;
    this.events = events;
  }

  public OptionChainReport chain(UUID simulationId, int pathIndex, LocalDate session) {
    return report(simulationId, pathIndex, session, chains::at);
  }

  public OptionChainReport chain(
      UUID simulationId, int pathIndex, LocalDate session, LocalDate expiry) {
    return report(
        simulationId,
        pathIndex,
        session,
        (assetId, path, index, rates, moves) ->
            chains.at(assetId, path, index, rates, expiry, moves));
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
        chainAt.at(
            simulation.id(),
            path,
            sessionIndex,
            ratesOf.apply(path.candles().get(sessionIndex).date()),
            events.calendarOf(simulation).moves()));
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
