package com.simulator.domain.forecast;

import com.simulator.domain.statistics.Distribution;
import java.util.Arrays;

public final class PriceDistribution {

  private final double[] sortedPrices;

  private PriceDistribution(double[] sortedPrices) {
    this.sortedPrices = sortedPrices;
  }

  public static PriceDistribution of(double[] prices) {
    double[] sorted = Arrays.stream(prices).sorted().toArray();
    if (sorted.length == 0) {
      throw new IllegalArgumentException("prices must not be empty");
    }
    if (!Arrays.stream(sorted).allMatch(price -> price > 0 && Double.isFinite(price))) {
      throw new IllegalArgumentException("prices must be finite and positive");
    }
    return new PriceDistribution(sorted);
  }

  public double percentile(double p) {
    return Distribution.percentile(sortedPrices, p);
  }

  public PriceInterval interval(int coveragePercent) {
    if (coveragePercent < 1 || coveragePercent > 99) {
      throw new IllegalArgumentException("coveragePercent must be in [1, 99]: " + coveragePercent);
    }
    // Una sola división de enteros da el mismo double que los literales de PercentileBand;
    // (1 - cobertura) / 2 daría 0,04999… en vez de 0,05.
    return new PriceInterval(
        percentile((100 - coveragePercent) / 200.0), percentile((100 + coveragePercent) / 200.0));
  }
}
