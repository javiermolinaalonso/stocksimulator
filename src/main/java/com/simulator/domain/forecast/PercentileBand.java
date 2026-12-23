package com.simulator.domain.forecast;

import com.simulator.domain.statistics.Distribution;
import java.util.Arrays;

public record PercentileBand(double p5, double p25, double p50, double p75, double p95) {

  public PercentileBand {
    // Negado para que NaN también se rechace.
    if (!(p5 <= p25 && p25 <= p50 && p50 <= p75 && p75 <= p95)) {
      throw new IllegalArgumentException("percentiles must not decrease");
    }
  }

  public static PercentileBand of(double[] values) {
    double[] sorted = Arrays.stream(values).sorted().toArray();
    if (!Arrays.stream(sorted).allMatch(Double::isFinite)) {
      throw new IllegalArgumentException("values must be finite");
    }
    return new PercentileBand(
        Distribution.percentile(sorted, 0.05),
        Distribution.percentile(sorted, 0.25),
        Distribution.percentile(sorted, 0.50),
        Distribution.percentile(sorted, 0.75),
        Distribution.percentile(sorted, 0.95));
  }
}
