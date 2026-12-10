package com.simulator.domain.engine;

public final class GjrGarchProcess implements PriceProcess {

  private final GjrGarchParameters parameters;
  private final StudentTInnovation innovation;
  private final double dailyDrift;
  private double variance;
  private double sessionShock;

  public GjrGarchProcess(GjrGarchParameters parameters) {
    this.parameters = parameters;
    this.innovation = new StudentTInnovation(parameters.degreesOfFreedom());
    this.dailyDrift =
        parameters.annualDrift() / GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
    this.variance = parameters.dailyLongRunVariance();
  }

  // La varianza de la sesión es fija: se actualiza en endSession, no entre el gap y el intradía.
  // La corrección de Itô −σ²/2 usa la varianza condicional del día, no la de largo plazo.
  @Override
  public double logReturn(double dayFraction, RandomProvider random) {
    if (!(dayFraction > 0) || dayFraction > 1) {
      throw new IllegalArgumentException("dayFraction must be in (0, 1]");
    }
    double shock = Math.sqrt(variance * dayFraction) * innovation.next(random);
    sessionShock += shock;
    return dayFraction * (dailyDrift - 0.5 * variance) + shock;
  }

  @Override
  public double dailyLogVolatility() {
    return Math.sqrt(variance);
  }

  // El choque total del día (gap + intradía) es el ε_t de la recursión GJR; γ solo actúa si es < 0.
  @Override
  public void endSession() {
    double reaction = parameters.alpha() + (sessionShock < 0 ? parameters.gamma() : 0);
    variance =
        parameters.omega() + reaction * sessionShock * sessionShock + parameters.beta() * variance;
    sessionShock = 0;
  }
}
