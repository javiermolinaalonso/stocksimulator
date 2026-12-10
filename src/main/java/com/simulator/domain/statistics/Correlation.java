package com.simulator.domain.statistics;

// Una correlación no calculable (pocos pares, serie sin dispersión o valor no finito) vale NaN en
// lugar de lanzar, como los momentos de Moments.
public final class Correlation {

  // CA-9 de #55: el retardo 20 necesita al menos 25 rendimientos, es decir, 20 + 5 pares.
  public static final int MIN_PAIRS = 5;

  private Correlation() {}

  public static double pearson(double[] x, double[] y) {
    if (x.length != y.length) {
      throw new IllegalArgumentException("x and y must have the same length");
    }
    if (x.length < MIN_PAIRS) {
      return Double.NaN;
    }
    double meanX = Moments.mean(x);
    double meanY = Moments.mean(y);
    double sxy = 0;
    double sxx = 0;
    double syy = 0;
    for (int i = 0; i < x.length; i++) {
      double dx = x[i] - meanX;
      double dy = y[i] - meanY;
      sxy += dx * dy;
      sxx += dx * dx;
      syy += dy * dy;
    }
    if (!Moments.hasDispersion(sxx, x.length) || !Moments.hasDispersion(syy, y.length)) {
      return Double.NaN;
    }
    // Cauchy-Schwarz acota el cociente a [−1, 1], pero el redondeo puede dar 1,0000000000000002
    // con series exactamente lineales.
    return Math.clamp(sxy / Math.sqrt(sxx * syy), -1.0, 1.0);
  }

  // Autocorrelación muestral estándar: covarianza con retardo sobre la varianza de toda la serie,
  // ambas con la media global. Así la secuencia es semidefinida positiva y no sale de [−1, 1].
  public static double autocorrelation(double[] x, int lag) {
    if (lag < 1) {
      throw new IllegalArgumentException("lag must be >= 1");
    }
    if (x.length - lag < MIN_PAIRS) {
      return Double.NaN;
    }
    double mean = Moments.mean(x);
    double covariance = 0;
    for (int t = 0; t + lag < x.length; t++) {
      covariance += (x[t] - mean) * (x[t + lag] - mean);
    }
    double variance = 0;
    for (double value : x) {
      double deviation = value - mean;
      variance += deviation * deviation;
    }
    if (!Moments.hasDispersion(variance, x.length)) {
      return Double.NaN;
    }
    return covariance / variance;
  }
}
