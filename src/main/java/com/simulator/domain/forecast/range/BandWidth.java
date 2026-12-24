package com.simulator.domain.forecast.range;

import com.simulator.domain.forecast.PriceInterval;
import com.simulator.domain.statistics.Distribution;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * Distancia típica (mediana) del cierre del corte a cada borde, como fracción de ese cierre.
 * Negativa si la deriva deja el cierre fuera de la banda.
 */
public record BandWidth(double down, double up) {

  static BandWidth typical(
      List<RangeOutcome> outcomes, Function<RangeOutcome, PriceInterval> band) {
    return new BandWidth(
        medianShare(outcomes, o -> o.cutClose() - band.apply(o).lower()),
        medianShare(outcomes, o -> band.apply(o).upper() - o.cutClose()));
  }

  private static double medianShare(
      List<RangeOutcome> outcomes, ToDoubleFunction<RangeOutcome> distance) {
    double[] shares =
        outcomes.stream()
            .mapToDouble(o -> distance.applyAsDouble(o) / o.cutClose())
            .sorted()
            .toArray();
    return Distribution.percentile(shares, 0.5);
  }
}
