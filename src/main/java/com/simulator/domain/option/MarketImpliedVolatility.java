package com.simulator.domain.option;

import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.DoubleUnaryOperator;

public final class MarketImpliedVolatility {

  public static final double MIN_SOLVER_VOLATILITY = 0.001;
  public static final double MAX_SOLVER_VOLATILITY = 5.0;

  private static final double SOLVER_TOLERANCE = 1e-12;

  private MarketImpliedVolatility() {}

  // Cotas abiertas de no arbitraje con dividendo continuo: una cota solo se alcanza con σ = 0
  // (inferior) o σ → ∞ (superior), así que ningún σ finito y positivo reproduce ese precio.
  public static boolean withinBounds(
      OptionType type,
      double price,
      double spot,
      double strike,
      double years,
      double riskFreeRate,
      double dividendYield) {
    Objects.requireNonNull(type, "type");
    validate(spot, strike, years);

    double discountedSpot = spot * Math.exp(-dividendYield * years);
    double discountedStrike = strike * Math.exp(-riskFreeRate * years);
    boolean call = type == OptionType.CALL;
    double upper = call ? discountedSpot : discountedStrike;
    double lower =
        Math.max(0, call ? discountedSpot - discountedStrike : discountedStrike - discountedSpot);
    // Un NaN o un infinito falla toda comparación, así que queda fuera sin tratarlo aparte.
    return price > lower && price < upper;
  }

  // Bisección: el precio es estrictamente creciente en σ dentro de las cotas, de modo que converge
  // siempre, sin punto inicial ni aleatoriedad, y el resultado depende solo de las entradas.
  public static OptionalDouble solve(
      OptionType type,
      double price,
      double spot,
      double strike,
      double years,
      double riskFreeRate,
      double dividendYield) {
    // Con T = 0 el precio es el intrínseco y no depende de σ: no hay volatilidad que invertir.
    if (!withinBounds(type, price, spot, strike, years, riskFreeRate, dividendYield)
        || years == 0) {
      return OptionalDouble.empty();
    }

    DoubleUnaryOperator priceAt =
        volatility ->
            BlackScholes.value(type, spot, strike, years, volatility, riskFreeRate, dividendYield)
                .price();
    double belowRange = priceAt.applyAsDouble(MIN_SOLVER_VOLATILITY) - price;
    double aboveRange = price - priceAt.applyAsDouble(MAX_SOLVER_VOLATILITY);
    if (Math.max(belowRange, aboveRange) > 0) {
      return OptionalDouble.empty();
    }

    double low = MIN_SOLVER_VOLATILITY;
    double high = MAX_SOLVER_VOLATILITY;
    while (high - low > SOLVER_TOLERANCE) {
      double middle = (low + high) / 2;
      if (priceAt.applyAsDouble(middle) < price) {
        low = middle;
      } else {
        high = middle;
      }
    }
    return OptionalDouble.of((low + high) / 2);
  }

  // Las negaciones rechazan también NaN, que falla toda comparación.
  private static void validate(double spot, double strike, double years) {
    if (!(Double.isFinite(years) && years >= 0)) {
      throw new InvalidOptionParametersException(
          "El plazo en años debe ser finito y no negativo: " + years);
    }
    if (!(Double.isFinite(spot) && spot > 0)) {
      throw new InvalidOptionParametersException(
          "El precio del subyacente debe ser finito y positivo: " + spot);
    }
    if (!(Double.isFinite(strike) && strike > 0)) {
      throw new InvalidOptionParametersException("El strike debe ser finito y positivo: " + strike);
    }
  }
}
