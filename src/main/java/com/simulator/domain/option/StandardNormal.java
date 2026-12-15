package com.simulator.domain.option;

final class StandardNormal {

  private static final double INV_SQRT_2PI = 1.0 / Math.sqrt(2 * Math.PI);

  // Φ(-37) ≈ 6e-300: más allá, la cola es 0 a efectos prácticos y exp(-x²/2) subdesborda.
  private static final double TAIL_CUTOFF = 37;
  private static final double FRACTION_FROM = 7.07106781186547;
  private static final int FRACTION_TERMS = 40;

  // Coeficientes de Hart (1968), algoritmo 5666, tal como los publica G. West (2005), «Better
  // approximations to cumulative normal functions». Del término de mayor grado al independiente.
  private static final double[] NUMERATOR = {
    3.52624965998911E-02,
    0.700383064443688,
    6.37396220353165,
    33.912866078383,
    112.079291497871,
    221.213596169931,
    220.206867912376
  };
  private static final double[] DENOMINATOR = {
    8.83883476483184E-02,
    1.75566716318264,
    16.064177579207,
    86.7807322029461,
    296.564248779674,
    637.333633378831,
    793.826512519948,
    440.413735824752
  };

  private StandardNormal() {}

  static double cdf(double x) {
    double tail = upperTail(Math.abs(x));
    // La cola se calcula siempre para |x| y la otra mitad es 1 - cola: así la cola izquierda
    // conserva precisión relativa (sin restar de 1) y cdf(x) + cdf(-x) = 1 salvo redondeo.
    return x > 0 ? 1 - tail : tail;
  }

  static double pdf(double x) {
    return INV_SQRT_2PI * Math.exp(-x * x / 2);
  }

  private static double upperTail(double abs) {
    if (abs > TAIL_CUTOFF) {
      return 0;
    }
    double exponential = Math.exp(-abs * abs / 2);
    if (abs < FRACTION_FROM) {
      return exponential * horner(NUMERATOR, abs) / horner(DENOMINATOR, abs);
    }
    return exponential * INV_SQRT_2PI / continuedFraction(abs);
  }

  private static double horner(double[] coefficients, double x) {
    double result = coefficients[0];
    for (int i = 1; i < coefficients.length; i++) {
      result = result * x + coefficients[i];
    }
    return result;
  }

  // Fracción continua de Laplace del cociente de Mills, x + 1/(x + 2/(x + 3/(x + ...))). La
  // versión truncada de West (4 términos, cierre 0.65) solo está ajustada cerca de x = 7.07 y
  // pierde precisión relativa en la cola (3e-9 en x = 10); con más términos queda el redondeo.
  private static double continuedFraction(double x) {
    double build = x;
    for (int k = FRACTION_TERMS; k >= 1; k--) {
      build = x + k / build;
    }
    return build;
  }
}
