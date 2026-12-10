package com.simulator.support;

import com.simulator.domain.engine.PriceModel;
import com.simulator.domain.engine.PriceProcess;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Modelo cuyo proceso anota cada llamada que recibe del motor, en orden. */
public final class RecordingPriceModel implements PriceModel {

  public static final String ID = "recording";
  public static final String DAILY_LOG_VOLATILITY = "dailyLogVolatility";
  public static final String END_SESSION = "endSession";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(ID, "Recording", List.of());

  private final List<String> calls = new ArrayList<>();

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public PriceModelSettings defaultSettings() {
    return settings(Map.of());
  }

  public static String logReturn(double dayFraction) {
    return "logReturn(" + dayFraction + ")";
  }

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public PriceProcess startPath(StrategyParameters parameters) {
    return new PriceProcess() {
      @Override
      public double logReturn(double dayFraction, RandomProvider random) {
        calls.add(RecordingPriceModel.logReturn(dayFraction));
        return 0.0;
      }

      @Override
      public double dailyLogVolatility() {
        calls.add(DAILY_LOG_VOLATILITY);
        return 0.01;
      }

      @Override
      public void endSession() {
        calls.add(END_SESSION);
      }
    };
  }

  @Override
  public double referenceAnnualVolatility(StrategyParameters parameters) {
    return 0.16;
  }
}
