package com.simulator.domain.statistics.facts;

import com.simulator.domain.statistics.Correlation;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

public record ReturnMemory(
    List<Double> returnAutocorrelations, List<Double> absoluteAutocorrelations, double band)
    implements FactSection {

  public static final int MAX_LAG = 20;

  public static final double BAND_Z = 1.96;

  public ReturnMemory {
    returnAutocorrelations = List.copyOf(returnAutocorrelations);
    absoluteAutocorrelations = List.copyOf(absoluteAutocorrelations);
  }

  public static ReturnMemory of(List<ReturnSeries> paths) {
    return new ReturnMemory(
        meanByLag(paths, ReturnSeries::returns),
        meanByLag(paths, ReturnSeries::absoluteReturns),
        band(paths.getFirst().size()));
  }

  private static List<Double> meanByLag(
      List<ReturnSeries> paths, Function<ReturnSeries, double[]> series) {
    List<double[]> perPath =
        paths.stream().map(path -> autocorrelations(series.apply(path))).toList();
    return Arrays.stream(PathAverages.meanByLag(perPath)).boxed().toList();
  }

  private static double[] autocorrelations(double[] values) {
    return IntStream.rangeClosed(1, MAX_LAG)
        .mapToDouble(lag -> Correlation.autocorrelation(values, lag))
        .toArray();
  }

  // Banda de ruido blanco ±1,96/√n. Depende solo de n, que es el mismo en todos los caminos, así
  // que la media de caminos (CA-7) es la banda de uno. Sin rendimientos, 1,96/√0 sería +∞ y no
  // «no calculable» (CA-9).
  private static double band(int returns) {
    return returns == 0 ? Double.NaN : BAND_Z / Math.sqrt(returns);
  }
}
