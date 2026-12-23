package com.simulator.domain.estimation;

// El JDK no trae ln Γ: aproximación de Lanczos con g = 7 y 9 coeficientes.
final class LogGamma {

  private static final double G = 7;
  private static final double[] COEFFICIENTS = {
    0.99999999999980993,
    676.5203681218851,
    -1259.1392167224028,
    771.32342877765313,
    -176.61502916214059,
    12.507343278686905,
    -0.13857109526572012,
    9.9843695780195716e-6,
    1.5056327351493116e-7
  };

  private LogGamma() {}

  static double of(double x) {
    if (!(x > 0)) {
      throw new IllegalArgumentException("x must be positive: " + x);
    }
    double series = COEFFICIENTS[0];
    for (int i = 1; i < COEFFICIENTS.length; i++) {
      series += COEFFICIENTS[i] / (x + i);
    }
    double t = x + G + 0.5;
    // La serie aproxima Γ(x + 1); restar ln x evita la fórmula de reflexión cerca de 0.
    return 0.5 * Math.log(2 * Math.PI)
        + (x + 0.5) * Math.log(t)
        - t
        + Math.log(series)
        - Math.log(x);
  }
}
