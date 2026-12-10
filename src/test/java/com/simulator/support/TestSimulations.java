package com.simulator.support;

import com.simulator.domain.engine.BrownianBridgeIntradayGenerator;
import com.simulator.domain.engine.GeometricBrownianMotionModel;
import com.simulator.domain.engine.GjrGarchModel;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TestSimulations {

  public static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  public static final LocalDate START = LocalDate.of(2026, 1, 2);
  public static final long SEED = 42L;

  private TestSimulations() {}

  public static SimulationConfig config() {
    return config(2, 5);
  }

  public static SimulationConfig config(int paths, int days) {
    return config(paths, days, gbm(0.08, 0.25));
  }

  public static SimulationConfig config(int paths, int days, PriceModelSettings model) {
    return new SimulationConfig("ACME", START, days, paths, SEED, 100.0, model);
  }

  public static PriceModelSettings gbm(double annualDrift, double annualVolatility) {
    return new GeometricBrownianMotionModel().settings(annualDrift, annualVolatility);
  }

  // Los parámetros que no se sobrescriben toman el valor por defecto del modelo.
  public static PriceModelSettings gjr(Map<String, String> overrides) {
    return new GjrGarchModel().settings(overrides);
  }

  public static SimulationEngine engine() {
    return engine(PriceModels.standard());
  }

  // Hasta que el GJR-GARCH esté en PriceModels.standard(), los tests lo registran a mano.
  public static SimulationEngine engineWithGjrGarch() {
    return engine(
        new PriceModels(List.of(new GeometricBrownianMotionModel(), new GjrGarchModel())));
  }

  private static SimulationEngine engine(PriceModels models) {
    return new SimulationEngine(
        TradingCalendar.weekdays(),
        new BrownianBridgeIntradayGenerator(),
        SeededRandomProvider::new,
        models);
  }
}
