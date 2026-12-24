package com.simulator.domain.forecast.range;

import com.simulator.domain.statistics.Distribution;
import java.util.Arrays;

/** Tamaños de los fallos de un lado, como fracción del cierre del corte. */
public record MissSizes(
    int count, double median, double p90, double max, int over1, int over3, int over5) {

  public static MissSizes of(double[] sizes) {
    double[] sorted = sizes.clone();
    Arrays.sort(sorted);
    return new MissSizes(
        sorted.length,
        percentile(sorted, 0.5),
        percentile(sorted, 0.9),
        percentile(sorted, 1),
        over(sorted, 0.01),
        over(sorted, 0.03),
        over(sorted, 0.05));
  }

  // Un lado sin fallos es un resultado normal: NaN en lugar de lanzar, como en Moments.
  private static double percentile(double[] sorted, double p) {
    return sorted.length == 0 ? Double.NaN : Distribution.percentile(sorted, p);
  }

  private static int over(double[] sizes, double threshold) {
    return (int) Arrays.stream(sizes).filter(size -> size > threshold).count();
  }
}
