package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.Objects;

public final class ImpliedVolatilitySurface {

  public static final double MIN_VOLATILITY = 0.05;
  public static final double MAX_VOLATILITY = 3.0;

  private final LocalDate session;
  private final double initialVariance;
  private final double longRunVariance;
  private final double meanReversionSpeed;

  public ImpliedVolatilitySurface(
      LocalDate session,
      double conditionalVolatility,
      double longRunVolatility,
      VolatilitySurfaceParameters parameters) {
    this.session = Objects.requireNonNull(session, "session");
    Objects.requireNonNull(parameters, "parameters");
    double premium = parameters.volatilityRiskPremium();
    double conditional =
        VolatilitySurfaceParameters.requireNonNegative(
            conditionalVolatility, "La volatilidad condicional");
    double longRun =
        VolatilitySurfaceParameters.requireNonNegative(
            longRunVolatility, "La volatilidad de largo plazo");
    // La prima se suma en puntos de volatilidad, no de varianza, y antes de elevar al cuadrado.
    this.initialVariance = square(conditional + premium);
    this.longRunVariance = square(longRun + premium);
    this.meanReversionSpeed = parameters.meanReversionSpeed();
  }

  public double atmVolatility(double years) {
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(Double.isFinite(years) && years >= 0)) {
      throw new InvalidOptionParametersException(
          "El plazo en años debe ser finito y no negativo: " + years);
    }
    double volatility;
    if (years == 0) {
      // En T = 0 el cociente w/T es 0/0: su límite es la varianza inicial.
      volatility = Math.sqrt(initialVariance);
    } else {
      // El máximo con 0 absorbe un w ligeramente negativo por redondeo (v0 = 0 y κT diminuto).
      volatility = Math.sqrt(Math.max(atmTotalVariance(years), 0) / years);
    }
    // Acotar la volatilidad conserva la monotonía de T·σ²: min y max de funciones no decrecientes
    // son no decrecientes.
    return Math.min(Math.max(volatility, MIN_VOLATILITY), MAX_VOLATILITY);
  }

  // Integral de la varianza a plazo v(s) = θ + (v0 − θ)·e^(−κs) entre 0 y T. Sin acotar, para que
  // el skew la reutilice. expm1 evita la cancelación de 1 − e^(−κT) cuando κT es pequeño.
  private double atmTotalVariance(double years) {
    double reversion = -Math.expm1(-meanReversionSpeed * years) / meanReversionSpeed;
    return longRunVariance * years + (initialVariance - longRunVariance) * reversion;
  }

  private static double square(double value) {
    return value * value;
  }
}
