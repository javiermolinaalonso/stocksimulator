package com.simulator.domain.statistics.facts;

import com.simulator.domain.statistics.Histogram;
import com.simulator.domain.statistics.HistogramBin;
import com.simulator.domain.statistics.Moments;
import java.util.Arrays;
import java.util.List;

public record FrequencyHistogram(List<FrequencyBin> bins) {

  public static final int MAX_BINS = 50;

  private static final double SQRT_TWO_PI = Math.sqrt(2 * Math.PI);

  public FrequencyHistogram {
    bins = List.copyOf(bins);
  }

  // Los caminos se juntan con bordes comunes: con el mismo nº de valores por camino, la cuota de
  // cada tramo en el conjunto es la media de las cuotas de cada camino, así que el histograma de la
  // media de caminos (CA-7) es el conjunto.
  public static FrequencyHistogram of(
      List<double[]> valuesPerPath, double mean, double standardDeviation) {
    double[] values = valuesPerPath.stream().flatMapToDouble(Arrays::stream).toArray();
    if (values.length == 0) {
      return new FrequencyHistogram(List.of());
    }
    // Los tramos siguen al nº de valores de un camino, no al de todos juntos: así la media de
    // caminos se dibuja con la misma resolución que cada camino.
    int bins = Histogram.binCount(values.length / valuesPerPath.size(), MAX_BINS);
    Histogram histogram = Histogram.of(Arrays.stream(values).boxed().toList(), bins);
    return new FrequencyHistogram(
        histogram.bins().stream()
            .map(bin -> frequencyBin(bin, values.length, mean, standardDeviation))
            .toList());
  }

  private static FrequencyBin frequencyBin(
      HistogramBin bin, int total, double mean, double standardDeviation) {
    return new FrequencyBin(
        bin.lower(),
        bin.upper(),
        (double) bin.count() / total,
        normalShare(bin.lower(), bin.upper(), mean, standardDeviation));
  }

  // Densidad normal en el punto medio por el ancho, no la integral del tramo: el JDK no trae erf y
  // la aproximación basta para dibujar la curva de referencia sobre el histograma.
  private static double normalShare(
      double lower, double upper, double mean, double standardDeviation) {
    if (!(Double.isFinite(standardDeviation) && Moments.hasDispersion(standardDeviation))) {
      return Double.NaN;
    }
    double z = ((lower + upper) / 2 - mean) / standardDeviation;
    return (upper - lower) * Math.exp(-z * z / 2) / SQRT_TWO_PI / standardDeviation;
  }
}
