package com.simulator.domain.forecast.walkforward;

import com.simulator.domain.estimation.EstimationFailedException;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.forecast.HorizonForecast;
import com.simulator.domain.forecast.PriceDistribution;
import com.simulator.domain.model.Candle;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

public final class WalkForward {

  private final Forecaster forecaster;

  public WalkForward(Forecaster forecaster) {
    this.forecaster = Objects.requireNonNull(forecaster, "forecaster");
  }

  /**
   * Los resultados van en orden de fecha. El evaluador se ejecuta en paralelo: debe ser una función
   * pura y no devolver {@code null}.
   */
  public <R> WalkForwardRun<R> run(
      UUID assetId,
      List<Candle> candles,
      WalkForwardPlan plan,
      Function<HorizonForecast, R> evaluator) {
    List<Candle> series = List.copyOf(candles);
    int[] cuts =
        IntStream.range(0, series.size())
            .filter(cut -> plan.includes(series.get(cut).date()))
            .toArray();
    int[] withHistory =
        Arrays.stream(cuts).filter(cut -> cut + 1 >= plan.method().minimumSessions()).toArray();
    int[] evaluable =
        Arrays.stream(withHistory).filter(cut -> cut + plan.horizon() < series.size()).toArray();
    // Repartir los cortes entre hilos no cambia el resultado: la semilla de cada uno sale de la
    // acción, la fecha y el modelo, no hay estado compartido y toList conserva el orden.
    List<R> results =
        Arrays.stream(evaluable)
            .parallel()
            .mapToObj(cut -> evaluate(assetId, series, cut, plan, evaluator))
            .flatMap(Optional::stream)
            .toList();
    Exclusions exclusions =
        new Exclusions(
            cuts.length - withHistory.length,
            withHistory.length - evaluable.length,
            evaluable.length - results.size());
    return new WalkForwardRun<>(results, exclusions);
  }

  private <R> Optional<R> evaluate(
      UUID assetId,
      List<Candle> series,
      int cut,
      WalkForwardPlan plan,
      Function<HorizonForecast, R> evaluator) {
    List<Candle> history = series.subList(0, cut + 1);
    PriceDistribution distribution;
    // El try no abarca al evaluador: un fallo suyo no es una exclusión.
    try {
      distribution = forecaster.distributionAt(assetId, history, plan.method(), plan.horizon());
    } catch (EstimationFailedException e) {
      return Optional.empty();
    }
    List<Candle> future = series.subList(cut + 1, cut + 1 + plan.horizon());
    return Optional.of(evaluator.apply(new HorizonForecast(history, distribution, future)));
  }
}
