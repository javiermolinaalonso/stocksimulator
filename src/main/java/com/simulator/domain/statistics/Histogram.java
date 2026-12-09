package com.simulator.domain.statistics;

import java.util.List;
import java.util.stream.IntStream;

public record Histogram(List<HistogramBin> bins) {

  public static final int MAX_BINS = 10;

  public Histogram {
    bins = List.copyOf(bins);
  }

  public static int binCount(int n) {
    return binCount(n, MAX_BINS);
  }

  public static int binCount(int n, int maxBins) {
    if (n < 1) {
      throw new IllegalArgumentException("n must be >= 1");
    }
    if (maxBins < 1) {
      throw new IllegalArgumentException("maxBins must be >= 1");
    }
    return Math.min(maxBins, (int) Math.ceil(Math.sqrt(n)));
  }

  public static Histogram of(List<Double> values) {
    return of(values, binCount(values.size()));
  }

  public static Histogram of(List<Double> values, int bins) {
    if (bins < 1) {
      throw new IllegalArgumentException("bins must be >= 1");
    }
    // Distribution ya rechaza la lista vacía y los no finitos; con HIGHER_IS_BETTER, worst y best
    // son el mínimo y el máximo del orden total de Arrays.sort, independientes del orden de
    // entrada.
    Distribution distribution = Distribution.of(values, Orientation.HIGHER_IS_BETTER);
    double[] edges = edges(distribution.worst(), distribution.best(), bins);
    int k = edges.length - 1;
    int[] counts = new int[k];
    int[] positiveCounts = new int[k];
    for (double value : values) {
      int bin = binOf(value, edges);
      counts[bin]++;
      if (value > 0) {
        positiveCounts[bin]++;
      }
    }
    return new Histogram(
        IntStream.range(0, k)
            .mapToObj(j -> new HistogramBin(edges[j], edges[j + 1], counts[j], positiveCounts[j]))
            .toList());
  }

  // Con todos los valores iguales, k > 1 daría tramos de ancho cero: se usa un único tramo. El
  // último borde es max y no min + k·ancho, que por redondeo podría no coincidir con él.
  private static double[] edges(double min, double max, int bins) {
    int k = max == min ? 1 : bins;
    double width = (max - min) / k;
    double[] edges = new double[k + 1];
    edges[0] = min;
    for (int j = 1; j < k; j++) {
      edges[j] = min + j * width;
    }
    edges[k] = max;
    return edges;
  }

  // Se compara con los mismos bordes publicados, no con floor((v − min)/ancho): así un valor igual
  // a un borde interior cae siempre en el tramo de la derecha, aunque haya error de redondeo.
  private static int binOf(double value, double[] edges) {
    int last = edges.length - 2;
    int bin = 0;
    while (bin < last && value >= edges[bin + 1]) {
      bin++;
    }
    return bin;
  }
}
