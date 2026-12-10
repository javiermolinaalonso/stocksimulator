package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.DecimalParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.List;
import java.util.Map;

public final class GjrGarchModel implements PriceModel {

  private static final String LONG_RUN_VOLATILITY = "longRunVolatility";
  private static final String ALPHA = "alpha";
  private static final String BETA = "beta";
  private static final String GAMMA = "gamma";
  private static final String DEGREES_OF_FREEDOM = "degreesOfFreedom";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "gjr-garch-t",
          "GJR-GARCH (t de Student)",
          List.of(
              GeometricBrownianMotionModel.ANNUAL_DRIFT_PARAMETER,
              new PercentParameter(
                  LONG_RUN_VOLATILITY, "Volatilidad a largo plazo", 0.25, 0.01, 2.0),
              new DecimalParameter(ALPHA, "α (reacción)", 0.05, 0.0, 1.0),
              new DecimalParameter(BETA, "β (persistencia)", 0.88, 0.0, 1.0),
              new DecimalParameter(GAMMA, "γ (asimetría)", 0.06, 0.0, 1.0),
              new DecimalParameter(DEGREES_OF_FREEDOM, "ν (grados de libertad)", 7.0, 2.0, 100.0)));

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public PriceProcess startPath(StrategyParameters parameters) {
    return new GjrGarchProcess(parametersOf(parameters));
  }

  @Override
  public double referenceAnnualVolatility(StrategyParameters parameters) {
    return parameters.decimal(LONG_RUN_VOLATILITY);
  }

  // Los rangos de DecimalParameter son cerrados: los extremos abiertos y la estacionariedad
  // dependen de varios valores a la vez y se validan aquí, con el error en el campo que corrige.
  @Override
  public PriceModelSettings settings(Map<String, String> raw) {
    StrategyParameters resolved = StrategyParameters.resolve(DESCRIPTOR, raw);
    for (String name : List.of(ALPHA, BETA, GAMMA)) {
      if (resolved.decimal(name) >= 1) {
        throw new InvalidStrategyParameterException(name, "Debe ser menor que 1");
      }
    }
    if (resolved.decimal(DEGREES_OF_FREEDOM) <= 2) {
      throw new InvalidStrategyParameterException(DEGREES_OF_FREEDOM, "Debe ser mayor que 2");
    }
    requireStationary(resolved);
    return PriceModel.super.settings(raw);
  }

  // GjrGarchParameters es la única fuente de la fórmula de persistencia: tras los controles
  // anteriores, su único rechazo posible es α + β + γ/2 ≥ 1.
  private static void requireStationary(StrategyParameters resolved) {
    try {
      parametersOf(resolved);
    } catch (IllegalArgumentException e) {
      throw new InvalidStrategyParameterException(
          BETA,
          "Con estos valores la volatilidad no se estabiliza: α + β + γ/2 debe ser menor que 1");
    }
  }

  private static GjrGarchParameters parametersOf(StrategyParameters parameters) {
    return new GjrGarchParameters(
        parameters.decimal(GeometricBrownianMotionModel.ANNUAL_DRIFT_PARAMETER.name()),
        parameters.decimal(LONG_RUN_VOLATILITY),
        parameters.decimal(ALPHA),
        parameters.decimal(BETA),
        parameters.decimal(GAMMA),
        parameters.decimal(DEGREES_OF_FREEDOM));
  }
}
