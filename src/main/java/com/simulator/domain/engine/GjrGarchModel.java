package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.DecimalParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.List;
import java.util.Map;

public final class GjrGarchModel implements RegimeAwarePriceModel {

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
                  LONG_RUN_VOLATILITY,
                  "Volatilidad a largo plazo",
                  AssetProfiles.LARGE_CAP.annualVolatility(),
                  0.01,
                  2.0),
              new DecimalParameter(
                  ALPHA, "α (reacción)", AssetProfiles.LARGE_CAP.alpha(), 0.0, 1.0),
              new DecimalParameter(
                  BETA, "β (persistencia)", AssetProfiles.LARGE_CAP.beta(), 0.0, 1.0),
              new DecimalParameter(
                  GAMMA, "γ (asimetría)", AssetProfiles.LARGE_CAP.gamma(), 0.0, 1.0),
              new DecimalParameter(
                  DEGREES_OF_FREEDOM,
                  "ν (grados de libertad)",
                  AssetProfiles.LARGE_CAP.degreesOfFreedom(),
                  2.0,
                  100.0)));

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public PriceProcess startPath(StrategyParameters parameters) {
    return new GjrGarchProcess(parametersOf(parameters));
  }

  // El proceso base solo aporta el estado inicial (varianza del perfil, no la del régimen de
  // partida): los de régimen lo comparten y cada uno aporta su ω.
  @Override
  public PriceProcess startPath(
      StrategyParameters parameters, MarketRegimeChain regimes, RandomProvider random) {
    GjrGarchProcess profile = new GjrGarchProcess(parametersOf(parameters));
    return RegimeSwitchingProcess.splitting(
        regimes,
        parameters.decimal(GeometricBrownianMotionModel.ANNUAL_DRIFT_PARAMETER.name()),
        parameters.decimal(LONG_RUN_VOLATILITY),
        profile::withLevels,
        random);
  }

  @Override
  public double referenceAnnualVolatility(StrategyParameters parameters) {
    return parameters.decimal(LONG_RUN_VOLATILITY);
  }

  @Override
  public Map<String, String> profileValues(AssetProfile profile) {
    return Map.of(
        GeometricBrownianMotionModel.ANNUAL_DRIFT_PARAMETER.name(),
        Double.toString(profile.annualDrift()),
        LONG_RUN_VOLATILITY,
        Double.toString(profile.annualVolatility()),
        ALPHA,
        Double.toString(profile.alpha()),
        BETA,
        Double.toString(profile.beta()),
        GAMMA,
        Double.toString(profile.gamma()),
        DEGREES_OF_FREEDOM,
        Double.toString(profile.degreesOfFreedom()));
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
    return RegimeAwarePriceModel.super.settings(raw);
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
