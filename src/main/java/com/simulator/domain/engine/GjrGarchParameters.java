package com.simulator.domain.engine;

public record GjrGarchParameters(
    double annualDrift,
    double longRunVolatility,
    double alpha,
    double beta,
    double gamma,
    double degreesOfFreedom) {

  public GjrGarchParameters {
    requireFinite(annualDrift, "annualDrift");
    requireFinite(longRunVolatility, "longRunVolatility");
    requireFinite(alpha, "alpha");
    requireFinite(beta, "beta");
    requireFinite(gamma, "gamma");
    requireFinite(degreesOfFreedom, "degreesOfFreedom");
    if (longRunVolatility <= 0) {
      throw new IllegalArgumentException("longRunVolatility must be positive");
    }
    requireUnitInterval(alpha, "alpha");
    requireUnitInterval(beta, "beta");
    requireUnitInterval(gamma, "gamma");
    if (degreesOfFreedom <= 2) {
      throw new IllegalArgumentException("degreesOfFreedom must be greater than 2");
    }
    // Con persistencia >= 1 la varianza incondicional omega / (1 - persistencia) no existe.
    if (persistence(alpha, beta, gamma) >= 1) {
      throw new IllegalArgumentException("alpha + beta + gamma / 2 must be less than 1");
    }
  }

  public double persistence() {
    return persistence(alpha, beta, gamma);
  }

  public double dailyDrift() {
    return annualDrift / GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
  }

  public double dailyLongRunVariance() {
    return longRunVolatility
        * longRunVolatility
        / GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
  }

  public double omega() {
    return dailyLongRunVariance() * (1 - persistence());
  }

  public double nextVariance(double variance, double shock) {
    double reaction = alpha + (shock < 0 ? gamma : 0);
    return omega() + reaction * shock * shock + beta * variance;
  }

  // γ pesa la mitad porque el choque es negativo solo la mitad de las veces (z simétrica).
  private static double persistence(double alpha, double beta, double gamma) {
    return alpha + beta + gamma / 2;
  }

  private static void requireFinite(double value, String name) {
    if (!Double.isFinite(value)) {
      throw new IllegalArgumentException(name + " must be finite");
    }
  }

  private static void requireUnitInterval(double value, String name) {
    if (value < 0 || value >= 1) {
      throw new IllegalArgumentException(name + " must be in [0, 1)");
    }
  }
}
