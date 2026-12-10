package com.simulator.support;

import com.simulator.domain.engine.PriceModel;
import com.simulator.domain.engine.PriceProcess;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.List;
import java.util.Map;

/** GARCH(1,1) de juguete: la varianza de cada camino depende del rendimiento anterior. */
public final class StatefulPriceModel implements PriceModel {

  public static final String ID = "stateful";
  static final double OMEGA = 5e-6;
  static final double ALPHA = 0.1;
  static final double BETA = 0.85;
  static final double LONG_RUN_VARIANCE = OMEGA / (1 - ALPHA - BETA);

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(ID, "Stateful", List.of());

  private int startPathCalls;

  public int startPathCalls() {
    return startPathCalls;
  }

  public PriceModelSettings defaultSettings() {
    return settings(Map.of());
  }

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public PriceProcess startPath(StrategyParameters parameters) {
    startPathCalls++;
    return new GarchProcess();
  }

  @Override
  public double referenceAnnualVolatility(StrategyParameters parameters) {
    return Math.sqrt(LONG_RUN_VARIANCE * 252);
  }

  public static final class GarchProcess implements PriceProcess {

    private double variance = LONG_RUN_VARIANCE;

    @Override
    public double logReturn(double dayFraction, RandomProvider random) {
      double logReturn = Math.sqrt(variance * dayFraction) * random.nextGaussian();
      variance = OMEGA + ALPHA * logReturn * logReturn / dayFraction + BETA * variance;
      return logReturn;
    }

    @Override
    public double dailyLogVolatility() {
      return Math.sqrt(variance);
    }
  }
}
