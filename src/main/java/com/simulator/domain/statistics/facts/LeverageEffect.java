package com.simulator.domain.statistics.facts;

import com.simulator.domain.statistics.Correlation;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

public record LeverageEffect(List<Double> correlations) implements FactSection {

  public static final int MAX_LAG = 10;

  public LeverageEffect {
    correlations = List.copyOf(correlations);
  }

  public static LeverageEffect of(List<ReturnSeries> paths) {
    List<double[]> perPath = paths.stream().map(LeverageEffect::correlations).toList();
    return new LeverageEffect(Arrays.stream(PathAverages.meanByLag(perPath)).boxed().toList());
  }

  // Pearson y no autocorrelación: r y |r| son series distintas, así que cada subserie de n − k
  // pares se centra en su propia media.
  private static double[] correlations(ReturnSeries path) {
    double[] returns = path.returns();
    double[] absoluteReturns = path.absoluteReturns();
    int n = returns.length;
    return IntStream.rangeClosed(1, MAX_LAG)
        .mapToDouble(lag -> {
          // Con n < k no hay pares: las subseries vacías dejan a Correlation decidir que no es
          // calculable (CA-9) sin repetir aquí su mínimo de pares.
          int pairs = Math.max(0, n - lag);
          return Correlation.pearson(
              Arrays.copyOfRange(returns, 0, pairs),
              Arrays.copyOfRange(absoluteReturns, n - pairs, n));
        })
        .toArray();
  }
}
