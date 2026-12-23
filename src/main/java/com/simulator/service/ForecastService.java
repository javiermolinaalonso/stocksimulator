package com.simulator.service;

import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.service.exceptions.InvalidForecastRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class ForecastService {

  private final SimulationService simulations;
  private final Forecaster forecaster;

  public ForecastService(SimulationService simulations, Forecaster forecaster) {
    this.simulations = simulations;
    this.forecaster = forecaster;
  }

  public ForecastReport forecast(
      UUID simulationId, int pathIndex, LocalDate session, String modelId, int horizon) {
    SimulationResult simulation = simulations.findById(simulationId);
    if (pathIndex < 0 || pathIndex >= simulation.paths().size()) {
      throw new ScenarioNotFoundException(pathIndex);
    }
    ForecastMethod method = ForecastMethod.of(modelId);
    requireHorizon(horizon);
    List<Candle> candles = simulation.paths().get(pathIndex).candles();
    // El dominio solo recibe la historia hasta el corte: así no puede mirar al futuro.
    List<Candle> history = historyUntil(candles, session, method.minimumSessions());
    return new ForecastReport(
        simulationId,
        simulation.config().ticker(),
        pathIndex,
        forecaster.forecast(simulation.id(), history, method, horizon));
  }

  private static void requireHorizon(int horizon) {
    if (horizon < 1 || horizon > Forecaster.MAX_HORIZON) {
      throw new InvalidForecastRequestException(
          "horizon",
          "El horizonte debe estar entre 1 y %d sesiones.".formatted(Forecaster.MAX_HORIZON));
    }
  }

  private static List<Candle> historyUntil(List<Candle> candles, LocalDate session, int minimum) {
    int cut = candles.stream().map(Candle::date).toList().indexOf(session);
    if (cut < 0) {
      throw invalidSession(
          "La fecha %s no es una sesión de esta acción: elige un día hábil entre %s y %s."
              .formatted(session, candles.getFirst().date(), candles.getLast().date()));
    }
    int sessions = cut + 1;
    if (sessions >= minimum) {
      return candles.subList(0, sessions);
    }
    throw invalidSession(
        candles.size() >= minimum
            ? ("La sesión %s no tiene historia suficiente: este modelo necesita %d sesiones hasta"
                    + " el día elegido. Elige una sesión desde el %s.")
                .formatted(session, minimum, candles.get(minimum - 1).date())
            : "Esta acción tiene %d sesiones y este modelo necesita al menos %d."
                .formatted(candles.size(), minimum));
  }

  private static InvalidForecastRequestException invalidSession(String message) {
    return new InvalidForecastRequestException("session", message);
  }
}
