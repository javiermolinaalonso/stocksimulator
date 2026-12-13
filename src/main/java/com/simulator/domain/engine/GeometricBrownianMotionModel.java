package com.simulator.domain.engine;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class GeometricBrownianMotionModel implements RegimeAwarePriceModel {

  static final PercentParameter ANNUAL_DRIFT_PARAMETER =
      new PercentParameter(
          "annualDrift", "Deriva anual", AssetProfiles.LARGE_CAP.annualDrift(), -1.0, 1.0);

  private static final String ANNUAL_DRIFT = ANNUAL_DRIFT_PARAMETER.name();
  private static final String ANNUAL_VOLATILITY = "annualVolatility";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "gbm",
          "Browniano geométrico",
          List.of(
              ANNUAL_DRIFT_PARAMETER,
              new PercentParameter(
                  ANNUAL_VOLATILITY,
                  "Volatilidad anual",
                  AssetProfiles.LARGE_CAP.annualVolatility(),
                  0.0,
                  2.0)));

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public PriceProcess startPath(StrategyParameters parameters) {
    return new GeometricBrownianMotion(
        parameters.decimal(ANNUAL_DRIFT), parameters.decimal(ANNUAL_VOLATILITY));
  }

  // La deriva de cada régimen es la del precio: GeometricBrownianMotion resta la corrección de Itô
  // −σ²/2 con la σ de ese mismo régimen, no con la del perfil.
  @Override
  public PriceProcess startPath(
      StrategyParameters parameters, MarketRegimeChain regimes, RandomProvider random) {
    double annualDrift = parameters.decimal(ANNUAL_DRIFT);
    double annualVolatility = parameters.decimal(ANNUAL_VOLATILITY);
    Map<MarketRegime, PriceProcess> processes = new EnumMap<>(MarketRegime.class);
    for (MarketRegime regime : MarketRegime.values()) {
      processes.put(
          regime,
          new GeometricBrownianMotion(
              regimes.regimeDrift(regime, annualDrift, annualVolatility),
              regimes.regimeVolatility(regime, annualVolatility)));
    }
    return new RegimeSwitchingProcess(regimes, processes, random);
  }

  @Override
  public double referenceAnnualVolatility(StrategyParameters parameters) {
    return parameters.decimal(ANNUAL_VOLATILITY);
  }

  @Override
  public Map<String, String> profileValues(AssetProfile profile) {
    return values(profile.annualDrift(), profile.annualVolatility());
  }

  public PriceModelSettings settings(double annualDrift, double annualVolatility) {
    return settings(values(annualDrift, annualVolatility));
  }

  // Double.toString vuelve al mismo double al parsearlo, así que la validación no altera el valor.
  private static Map<String, String> values(double annualDrift, double annualVolatility) {
    return Map.of(
        ANNUAL_DRIFT, Double.toString(annualDrift),
        ANNUAL_VOLATILITY, Double.toString(annualVolatility));
  }
}
