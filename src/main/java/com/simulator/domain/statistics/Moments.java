package com.simulator.domain.statistics;

// Un momento no calculable vale NaN en lugar de lanzar: el informe de hechos estilizados (#55)
// muestra así las métricas que una muestra corta, sin dispersión o no finita no permite calcular.
public record Moments(
    int count, double mean, double sampleVariance, double skewness, double kurtosis) {

  // Una serie constante cuya media no es exacta en binario (0,1 repetido) deja desviaciones de
  // ~1e-17 que solo son ruido de redondeo de la media, y los rendimientos de una tendencia
  // exponencial difieren en unos ulp del cociente (~1e-16). Ese ruido daría asimetría, curtosis,
  // colas y correlaciones espurias (#95). La cota es absoluta y no relativa a |x| porque toda
  // serie del informe es adimensional (rendimientos y gaps, cociente de precios ≈ 1) o un volumen
  // entero, exacto. Una desviación diaria realista (≥ 1e-4) queda ocho órdenes por encima, así
  // que da igual aplicarla a la desviación muestral o a la poblacional (factor ≤ √2).
  private static final double MIN_DEVIATION = 1e-12;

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
    if (!hasDispersion(squares, n)) {
      return new Moments(n, mean, sampleVariance, Double.NaN, Double.NaN);
    }
    // Momentos centrales poblacionales (divisor n) y curtosis no en exceso: la normal vale 3.
    double m2 = squares / n;
    return new Moments(
        n, mean, sampleVariance, cubes / n / Math.pow(m2, 1.5), fourths / n / (m2 * m2));
  }

  public static boolean hasDispersion(double standardDeviation) {
    return standardDeviation > MIN_DEVIATION;
  }

  // Desviación poblacional √(Σd²/n), la de los momentos centrales y las correlaciones.
  static boolean hasDispersion(double squaredDeviations, int count) {
    return hasDispersion(Math.sqrt(squaredDeviations / count));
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
