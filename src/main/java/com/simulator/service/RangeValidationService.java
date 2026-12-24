package com.simulator.service;

import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.forecast.range.RangeIntervals;
import com.simulator.domain.forecast.range.RangeOutcome;
import com.simulator.domain.forecast.range.RangeValidation;
import com.simulator.domain.forecast.walkforward.Exclusions;
import com.simulator.domain.forecast.walkforward.WalkForward;
import com.simulator.domain.forecast.walkforward.WalkForwardPlan;
import com.simulator.domain.forecast.walkforward.WalkForwardRun;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.service.exceptions.InvalidForecastRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import java.util.ArrayList;
import java.util.List;

public class RangeValidationService {

  private static final int MIN_COVERAGE = 1;
  private static final int MAX_COVERAGE = 99;

  private final SimulationService simulations;
  private final WalkForward walkForward;

  public RangeValidationService(SimulationService simulations, WalkForward walkForward) {
    this.simulations = simulations;
    this.walkForward = walkForward;
  }

  public RangeValidationReport validate(RangeValidationQuery query) {
    SimulationResult simulation = simulations.findById(query.simulationId());
    int pathIndex = query.pathIndex();
    if (pathIndex < 0 || pathIndex >= simulation.paths().size()) {
      throw new ScenarioNotFoundException(pathIndex);
    }
    // Todo se valida antes de recorrer los cortes: el recorrido puede tardar minutos.
    ForecastMethod method = ForecastMethod.of(query.modelId());
    requireHorizon(query.horizon());
    RangeIntervals intervals = intervals(query.inner(), query.outer());
    if (query.from().isAfter(query.to())) {
      throw new InvalidForecastRequestException(
          "from", "La fecha inicial no puede ser posterior a la final.");
    }
    WalkForwardPlan plan = new WalkForwardPlan(query.from(), query.to(), method, query.horizon());
    List<Candle> candles = simulation.paths().get(pathIndex).candles();
    WalkForwardRun<RangeOutcome> run =
        walkForward.run(
            simulation.id(), candles, plan, forecast -> RangeOutcome.of(forecast, intervals));
    if (run.results().isEmpty()) {
      throw nothingEvaluated(plan, candles, run.exclusions());
    }
    return new RangeValidationReport(
        simulation.id(),
        simulation.config().ticker(),
        pathIndex,
        plan,
        run.exclusions(),
        RangeValidation.of(run.results(), intervals, plan.horizon()));
  }

  private static void requireHorizon(int horizon) {
    if (horizon < 1 || horizon > Forecaster.MAX_HORIZON) {
      throw new InvalidForecastRequestException(
          "horizon",
          "El plazo debe estar entre 1 y %d sesiones.".formatted(Forecaster.MAX_HORIZON));
    }
  }

  private static RangeIntervals intervals(int inner, int outer) {
    requireCoverage("inner", "interior", inner);
    requireCoverage("outer", "exterior", outer);
    if (inner >= outer) {
      throw new InvalidForecastRequestException(
          "inner", "El intervalo interior debe ser menor que el exterior.");
    }
    return new RangeIntervals(inner, outer);
  }

  private static void requireCoverage(String parameter, String name, int percent) {
    if (percent < MIN_COVERAGE || percent > MAX_COVERAGE) {
      throw new InvalidForecastRequestException(
          parameter,
          "El intervalo %s debe ser un porcentaje entre %d y %d."
              .formatted(name, MIN_COVERAGE, MAX_COVERAGE));
    }
  }

  private static InvalidForecastRequestException nothingEvaluated(
      WalkForwardPlan plan, List<Candle> candles, Exclusions exclusions) {
    // Sin resultados ni exclusiones, el periodo no tenía ningún corte.
    if (exclusions.total() == 0) {
      return new InvalidForecastRequestException(
          "from",
          "El periodo elegido no contiene ninguna sesión de esta acción: hay datos entre %s y %s."
              .formatted(candles.getFirst().date(), candles.getLast().date()));
    }
    List<String> reasons = new ArrayList<>();
    reasons.add("No se puede evaluar ningún día del periodo elegido.");
    if (exclusions.insufficientHistory() > 0) {
      reasons.add(
          "Días sin las %d sesiones de historia que necesita este modelo: %d."
              .formatted(plan.method().minimumSessions(), exclusions.insufficientHistory()));
    }
    if (exclusions.insufficientFuture() > 0) {
      reasons.add(
          "Días sin sesiones posteriores suficientes para comprobar un plazo de %d: %d."
              .formatted(plan.horizon(), exclusions.insufficientFuture()));
    }
    if (exclusions.estimationFailed() > 0) {
      reasons.add(
          "Días en los que no se pudo estimar el modelo: %d."
              .formatted(exclusions.estimationFailed()));
    }
    // Se señala el plazo solo cuando es lo único que falla: acortarlo puede bastar.
    String parameter = exclusions.insufficientFuture() == exclusions.total() ? "horizon" : "from";
    return new InvalidForecastRequestException(parameter, String.join(" ", reasons));
  }
}
