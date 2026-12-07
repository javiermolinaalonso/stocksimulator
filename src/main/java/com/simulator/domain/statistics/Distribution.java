package com.simulator.domain.statistics;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record Distribution(
    double mean, double median, double p5, double p95, double worst, double best) {

  public static Distribution of(List<Double> values, Orientation orientation) {
    Objects.requireNonNull(orientation, "orientation");
    requireNonEmpty(values.size());
    double[] sorted = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
    if (!Arrays.stream(sorted).allMatch(Double::isFinite)) {
      throw new IllegalArgumentException("values must be finite");
    }
    double min = sorted[0];
    double max = sorted[sorted.length - 1];
    double mean = mean(sorted);
    double median = percentile(sorted, 0.5);
    double p5 = percentile(sorted, 0.05);
    double p95 = percentile(sorted, 0.95);
    return orientation == Orientation.HIGHER_IS_BETTER
        ? new Distribution(mean, median, p5, p95, min, max)
        : new Distribution(mean, median, p5, p95, max, min);
  }

  // Interpolación lineal en la posición (n − 1)·p: equivale a PERCENTIL.INC.
  public static double percentile(double[] sortedAscending, double p) {
    requireNonEmpty(sortedAscending.length);
    // Negado para que NaN también se rechace.
    if (!(p >= 0 && p <= 1)) {
      throw new IllegalArgumentException("p must be within [0, 1]");
    }
    int last = sortedAscending.length - 1;
    double position = last * p;
    int lo = (int) Math.floor(position);
    int hi = Math.min(lo + 1, last);
    return sortedAscending[lo] + (position - lo) * (sortedAscending[hi] - sortedAscending[lo]);
  }

  private static void requireNonEmpty(int size) {
    if (size == 0) {
      throw new IllegalArgumentException("values must not be empty");
    }
  }

  // Sumar las desviaciones respecto al mínimo en orden ascendente (el orden total de
  // Arrays.sort, con -0.0 antes que 0.0) hace la media bit a bit independiente del orden de
  // entrada, exacta cuando todos los valores son iguales y nunca menor que el mínimo.
  private static double mean(double[] sorted) {
    double min = sorted[0];
    double deviations = 0;
    for (double value : sorted) {
      deviations += value - min;
    }
    return min + deviations / sorted.length;
  }
}
