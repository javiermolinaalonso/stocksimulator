package com.simulator.domain.statistics.facts;

import com.simulator.domain.statistics.Moments;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;

// CA-7 de #55: la media de caminos promedia cada métrica, no la calcula sobre los caminos juntos.
// NaN se propaga a propósito (CA-9): si un camino no puede calcular una métrica, la media tampoco.
final class PathAverages {

  private PathAverages() {}

  // Moments suma en orden de camino y divide por el número de caminos: una sola fórmula de media.
  static double mean(double[] metricPerPath) {
    return Moments.of(metricPerPath).mean();
  }

  static <T> double mean(List<T> paths, ToDoubleFunction<T> metric) {
    return mean(paths.stream().mapToDouble(metric).toArray());
  }

  static double[] meanByLag(List<double[]> valuesPerPath) {
    return IntStream.range(0, valuesPerPath.getFirst().length)
        .mapToDouble(lag -> mean(valuesPerPath, values -> values[lag]))
        .toArray();
  }
}
