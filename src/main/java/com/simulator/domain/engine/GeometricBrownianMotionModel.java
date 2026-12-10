package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.List;
import java.util.Map;

public final class GeometricBrownianMotionModel implements PriceModel {

  static final PercentParameter ANNUAL_DRIFT_PARAMETER =
      new PercentParameter("annualDrift", "Deriva anual", 0.08, -1.0, 1.0);

  private static final String ANNUAL_DRIFT = ANNUAL_DRIFT_PARAMETER.name();
  private static final String ANNUAL_VOLATILITY = "annualVolatility";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "gbm",
          "Browniano geométrico",
          List.of(
              ANNUAL_DRIFT_PARAMETER,
              new PercentParameter(ANNUAL_VOLATILITY, "Volatilidad anual", 0.25, 0.0, 2.0)));

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public PriceProcess startPath(StrategyParameters parameters) {
    return new GeometricBrownianMotion(
        parameters.decimal(ANNUAL_DRIFT), parameters.decimal(ANNUAL_VOLATILITY));
  }

  @Override
  public double referenceAnnualVolatility(StrategyParameters parameters) {
    return parameters.decimal(ANNUAL_VOLATILITY);
  }

  // Double.toString vuelve al mismo double al parsearlo, así que la validación no altera el valor.
  public PriceModelSettings settings(double annualDrift, double annualVolatility) {
    return settings(
        Map.of(
            ANNUAL_DRIFT, Double.toString(annualDrift),
            ANNUAL_VOLATILITY, Double.toString(annualVolatility)));
  }
}
