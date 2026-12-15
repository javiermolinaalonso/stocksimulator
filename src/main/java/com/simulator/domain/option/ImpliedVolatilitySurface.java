package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public final class ImpliedVolatilitySurface {

  public static final double MIN_VOLATILITY = 0.05;
  public static final double MAX_VOLATILITY = 3.0;

  private static final double CALL_WING_FLOOR = 0.8;

  private final LocalDate session;
  private final double initialVariance;
  private final double longRunVariance;
  private final double meanReversionSpeed;
  private final double skew;
  private final double moneynessVarianceFloor;
  private final List<ScheduledEventMove> events;

  public ImpliedVolatilitySurface(
      LocalDate session,
      double conditionalVolatility,
      double longRunVolatility,
      VolatilitySurfaceParameters parameters) {
    this(session, conditionalVolatility, longRunVolatility, parameters, List.of());
  }

  public ImpliedVolatilitySurface(
      LocalDate session,
      double conditionalVolatility,
      double longRunVolatility,
      VolatilitySurfaceParameters parameters,
      List<ScheduledEventMove> events) {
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
    this.skew = parameters.skew();
    // Un día natural de varianza (con suelo en la volatilidad mínima) evita dividir por 0 en el
    // 0DTE al cierre y en estados con volatilidad 0, donde w(T) = 0.
    this.moneynessVarianceFloor =
        Math.max(initialVariance, MIN_VOLATILITY * MIN_VOLATILITY) / TimeToExpiry.DAYS_PER_YEAR;
    this.events = List.copyOf(Objects.requireNonNull(events, "events"));
  }

  public double atmVolatility(double years) {
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(Double.isFinite(years) && years >= 0)) {
      throw new InvalidOptionParametersException(
          "El plazo en años debe ser finito y no negativo: " + years);
    }
    return boundedVolatility(years, atmTotalVariance(years), 1, 0);
  }

  public double volatility(
      double spot, double strike, LocalDate expiry, double remainingSessionFraction) {
    requirePositive(spot, "El precio del subyacente");
    requirePositive(strike, "El strike");
    double years = TimeToExpiry.years(session, expiry, remainingSessionFraction);
    double atmVariance = atmTotalVariance(years);
    // Diferencia de logaritmos en lugar de log(K/S): el cociente se desborda a 0 o ∞ con precios
    // extremos y u dejaría de ser finito.
    double logMoneyness = Math.log(strike) - Math.log(spot);
    // Estandarizar por la desviación total hace el skew en k más empinado a corto plazo y lo
    // aplana como 1/√T a largo plazo.
    double standardized = logMoneyness / Math.sqrt(atmVariance + moneynessVarianceFloor);
    return boundedVolatility(years, atmVariance, skewRatio(standardized), eventVariance(expiry));
  }

  private double boundedVolatility(
      double years, double atmVariance, double ratio, double eventVariance) {
    double volatility;
    if (years == 0) {
      // En T = 0 el cociente W/T es 0/0: su límite es la volatilidad inicial por la razón del skew.
      volatility = Math.sqrt(initialVariance) * ratio;
    } else {
      // El máximo con 0 absorbe un w ligeramente negativo por redondeo (v0 = 0 y κT diminuto).
      volatility = Math.sqrt(Math.max(atmVariance * ratio * ratio + eventVariance, 0) / years);
    }
    // Acotar la volatilidad conserva la monotonía de T·σ²: min y max de funciones no decrecientes
    // son no decrecientes.
    return Math.min(Math.max(volatility, MIN_VOLATILITY), MAX_VOLATILITY);
  }

  // Los puts OTM (u <= 0) suben sin techo con la distancia; las calls OTM bajan hasta un suelo y
  // nunca superan el ATM.
  private double skewRatio(double standardizedMoneyness) {
    double ratio = 1 - skew * standardizedMoneyness;
    return standardizedMoneyness > 0 ? Math.max(ratio, CALL_WING_FLOOR) : ratio;
  }

  // Un evento en la sesión o antes ya está en el precio; uno en el día del vencimiento cuenta.
  private double eventVariance(LocalDate expiry) {
    double variance = 0;
    for (ScheduledEventMove event : events) {
      if (event.date().isAfter(session) && !event.date().isAfter(expiry)) {
        variance += event.logMoveVolatility() * event.logMoveVolatility();
      }
    }
    return variance;
  }

  // Integral de la varianza a plazo v(s) = θ + (v0 − θ)·e^(−κs) entre 0 y T. Sin acotar, para que
  // el skew la reutilice. expm1 evita la cancelación de 1 − e^(−κT) cuando κT es pequeño.
  private double atmTotalVariance(double years) {
    double reversion = -Math.expm1(-meanReversionSpeed * years) / meanReversionSpeed;
    return longRunVariance * years + (initialVariance - longRunVariance) * reversion;
  }

  // La negación rechaza también NaN, que falla toda comparación.
  private static void requirePositive(double value, String name) {
    if (!(Double.isFinite(value) && value > 0)) {
      throw new InvalidOptionParametersException(name + " debe ser finito y positivo: " + value);
    }
  }

  private static double square(double value) {
    return value * value;
  }
}
