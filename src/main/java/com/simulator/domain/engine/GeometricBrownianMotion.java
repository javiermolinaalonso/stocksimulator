package com.simulator.domain.engine;

public record GeometricBrownianMotion(
    double annualDrift, double annualVolatility, int tradingDaysPerYear) implements PriceProcess {

  public static final int DEFAULT_TRADING_DAYS_PER_YEAR = 252;

  public GeometricBrownianMotion(double annualDrift, double annualVolatility) {
    this(annualDrift, annualVolatility, DEFAULT_TRADING_DAYS_PER_YEAR);
  }

  public GeometricBrownianMotion {
    if (!Double.isFinite(annualDrift)) {
      throw new IllegalArgumentException("annualDrift must be finite");
    }
    if (!Double.isFinite(annualVolatility) || annualVolatility < 0) {
      throw new IllegalArgumentException("annualVolatility must be finite and non-negative");
    }
    if (tradingDaysPerYear < 1) {
      throw new IllegalArgumentException("tradingDaysPerYear must be >= 1");
    }
  }

  // Inversa de la corrección de Itô de logReturn: E[r] = (μ − σ²/2) / 252.
  public static double annualDrift(double meanDailyLogReturn, double annualVolatility) {
    return DEFAULT_TRADING_DAYS_PER_YEAR * meanDailyLogReturn
        + 0.5 * annualVolatility * annualVolatility;
  }

  @Override
  public double logReturn(double dayFraction, RandomProvider random) {
    if (!(dayFraction > 0) || dayFraction > 1) {
      throw new IllegalArgumentException("dayFraction must be in (0, 1]");
    }
    double dt = dayFraction / tradingDaysPerYear;
    double drift = (annualDrift - 0.5 * annualVolatility * annualVolatility) * dt;
    double diffusion = annualVolatility * Math.sqrt(dt) * random.nextGaussian();
    return drift + diffusion;
  }

  @Override
  public double dailyLogVolatility() {
    return annualVolatility / Math.sqrt(tradingDaysPerYear);
  }
}
