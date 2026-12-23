package com.simulator.domain.engine;

public final class GjrGarchProcess implements PriceProcess {

  private final GjrGarchParameters parameters;
  private final StudentTInnovation innovation;
  private final double dailyDrift;
  private final ConditionalVariance state;

  public GjrGarchProcess(GjrGarchParameters parameters) {
    this(parameters, new ConditionalVariance(parameters.dailyLongRunVariance()));
  }

  public static GjrGarchProcess startingAt(GjrGarchParameters parameters, double dailyVariance) {
    if (!Double.isFinite(dailyVariance) || dailyVariance <= 0) {
      throw new IllegalArgumentException("dailyVariance must be positive and finite");
    }
    return new GjrGarchProcess(parameters, new ConditionalVariance(dailyVariance));
  }

  private GjrGarchProcess(GjrGarchParameters parameters, ConditionalVariance state) {
    this.parameters = parameters;
    this.innovation = new StudentTInnovation(parameters.degreesOfFreedom());
    this.dailyDrift =
        parameters.annualDrift() / GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
    this.state = state;
  }

  // La varianza se comparte para que el régimen module solo el nivel de largo plazo (ω) y la
  // memoria siga siendo la del GARCH. No se reescala al cambiar de régimen: sumaría saltos de
  // volatilidad y duplicaría la persistencia que ya aporta la cadena.
  GjrGarchProcess withLevels(double annualDrift, double longRunVolatility) {
    GjrGarchParameters levels =
        new GjrGarchParameters(
            annualDrift,
            longRunVolatility,
            parameters.alpha(),
            parameters.beta(),
            parameters.gamma(),
            parameters.degreesOfFreedom());
    return new GjrGarchProcess(levels, state);
  }

  // La varianza de la sesión es fija: se actualiza en endSession, no entre el gap y el intradía.
  // La corrección de Itô −σ²/2 usa la varianza condicional del día, no la de largo plazo.
  @Override
  public double logReturn(double dayFraction, RandomProvider random) {
    if (!(dayFraction > 0) || dayFraction > 1) {
      throw new IllegalArgumentException("dayFraction must be in (0, 1]");
    }
    double shock = Math.sqrt(state.variance * dayFraction) * innovation.next(random);
    state.sessionShock += shock;
    return dayFraction * (dailyDrift - 0.5 * state.variance) + shock;
  }

  @Override
  public double dailyLogVolatility() {
    return Math.sqrt(state.variance);
  }

  // El choque total del día (gap + intradía) es el ε_t de la recursión GJR.
  @Override
  public void endSession() {
    state.variance = parameters.nextVariance(state.variance, state.sessionShock);
    state.sessionShock = 0;
  }

  private static final class ConditionalVariance {
    private double variance;
    private double sessionShock;

    private ConditionalVariance(double variance) {
      this.variance = variance;
    }
  }
}
