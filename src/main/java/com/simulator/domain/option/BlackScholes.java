package com.simulator.domain.option;

import java.util.Objects;

public final class BlackScholes {

  public static final double DEFAULT_RISK_FREE_RATE = 0.04;

  private static final double VOLATILITY_POINTS = 100;

  private BlackScholes() {}

  public static OptionValuation value(
      OptionType type,
      double spot,
      double strike,
      double years,
      double volatility,
      double riskFreeRate,
      double dividendYield) {
    Objects.requireNonNull(type, "type");
    validate(spot, strike, years, volatility, riskFreeRate, dividendYield);

    // La put es la call con el signo girado (N(-x) en lugar de 1 - N(x)): una sola fórmula para
    // ambas y sin restar de 1 en la cola, donde se perdería precisión.
    double sign = type == OptionType.CALL ? 1 : -1;
    if (years == 0) {
      return atExpiry(sign, spot, strike);
    }

    double sqrtYears = Math.sqrt(years);
    double volatilityRoot = volatility * sqrtYears;
    double d1 =
        (Math.log(spot / strike)
                + (riskFreeRate - dividendYield + volatility * volatility / 2) * years)
            / volatilityRoot;
    double d2 = d1 - volatilityRoot;
    double discountedStrike = strike * Math.exp(-riskFreeRate * years);
    // Merton: el dividendo continuo descuenta el subyacente igual que el tipo descuenta el strike.
    double dividendDiscount = Math.exp(-dividendYield * years);
    double discountedSpot = spot * dividendDiscount;
    double density = StandardNormal.pdf(d1);
    double nd1 = StandardNormal.cdf(sign * d1);
    double nd2 = StandardNormal.cdf(sign * d2);

    double price = sign * (discountedSpot * nd1 - discountedStrike * nd2);
    double delta = sign * dividendDiscount * nd1;
    double gamma = dividendDiscount * density / (spot * volatilityRoot);
    double vega = discountedSpot * density * sqrtYears / VOLATILITY_POINTS;
    // r y q van en un mismo paréntesis para que con q = 0 la resta sea x − (+0.0) y conserve hasta
    // el signo de un cero, como antes de existir el dividendo.
    double annualTheta =
        -discountedSpot * density * volatility / (2 * sqrtYears)
            - sign * (riskFreeRate * discountedStrike * nd2 - dividendYield * discountedSpot * nd1);
    return new OptionValuation(price, delta, gamma, annualTheta / TimeToExpiry.DAYS_PER_YEAR, vega);
  }

  // Con T = 0 el valor es el intrínseco y la delta de la call es un escalón (0,5 en ATM): así
  // Δcall − Δput = 1 también en el vencimiento. Gamma, theta y vega no tienen sentido y valen 0.
  private static OptionValuation atExpiry(double sign, double spot, double strike) {
    double price = Math.max(0, sign * (spot - strike));
    double callDelta = spot > strike ? 1 : spot == strike ? 0.5 : 0;
    double delta = sign > 0 ? callDelta : callDelta - 1;
    return new OptionValuation(price, delta, 0, 0, 0);
  }

  // Las negaciones rechazan también NaN, que falla toda comparación.
  private static void validate(
      double spot,
      double strike,
      double years,
      double volatility,
      double riskFreeRate,
      double dividendYield) {
    if (!(Double.isFinite(volatility) && volatility > 0)) {
      throw new InvalidOptionParametersException(
          "La volatilidad debe ser finita y positiva: " + volatility);
    }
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
    if (!Double.isFinite(riskFreeRate)) {
      throw new InvalidOptionParametersException(
          "El tipo libre de riesgo debe ser finito: " + riskFreeRate);
    }
    if (!Double.isFinite(dividendYield)) {
      throw new InvalidOptionParametersException(
          "El dividendo continuo debe ser finito: " + dividendYield);
    }
  }
}
