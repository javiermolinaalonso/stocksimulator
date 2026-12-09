package com.simulator.domain.statistics;

// Un momento no calculable vale NaN en lugar de lanzar: el informe de hechos estilizados (#55)
// muestra así las métricas que una muestra corta, constante o no finita no permite calcular.
public record Moments(
    int count, double mean, double sampleVariance, double skewness, double kurtosis) {

  // Dos pasadas (media y luego desviaciones) en lugar de Σx² − n·x̄², que cancela cuando los
  // valores son casi iguales y puede dar una varianza negativa. RealizedStatistics depende de
  // este orden de sumas para dar la misma volatilidad bit a bit.
  public static Moments of(double[] values) {
    int n = values.length;
    double mean = mean(values);
    double squares = 0;
    double cubes = 0;
    double fourths = 0;
    for (double value : values) {
      double deviation = value - mean;
      double square = deviation * deviation;
      squares += square;
      cubes += square * deviation;
      fourths += square * square;
    }
    double sampleVariance = n < 2 ? Double.NaN : squares / (n - 1);
    // Momentos centrales poblacionales (divisor n) y curtosis no en exceso: la normal vale 3. Con
    // m2 = 0 (muestra constante o de un solo valor) los cocientes son 0/0 = NaN.
    double m2 = squares / n;
    double skewness = cubes / n / Math.pow(m2, 1.5);
    double kurtosis = fourths / n / (m2 * m2);
    return new Moments(n, mean, sampleVariance, skewness, kurtosis);
  }

  static double mean(double[] values) {
    double sum = 0;
    for (double value : values) {
      sum += value;
    }
    return sum / values.length;
  }

  public double sampleStandardDeviation() {
    return Math.sqrt(sampleVariance);
  }
}
