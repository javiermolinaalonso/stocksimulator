package com.simulator.domain.engine;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Proceso de un camino con régimen oculto: delega en el proceso del régimen actual y solo cambia de
 * régimen al terminar la sesión. Guarda el generador del camino porque {@code endSession()} no
 * recibe uno, y así {@link PriceProcess} no cambia.
 */
public final class RegimeSwitchingProcess implements PriceProcess {

  @FunctionalInterface
  interface RegimeLevels {
    PriceProcess start(double annualDrift, double annualVolatility);
  }

  private final MarketRegimeChain chain;
  private final Map<MarketRegime, PriceProcess> processes = new EnumMap<>(MarketRegime.class);
  private final RandomProvider random;
  private MarketRegime current;

  public RegimeSwitchingProcess(
      MarketRegimeChain chain, Map<MarketRegime, PriceProcess> processes, RandomProvider random) {
    this.chain = Objects.requireNonNull(chain, "chain");
    Objects.requireNonNull(processes, "processes");
    this.random = Objects.requireNonNull(random, "random");
    for (MarketRegime regime : MarketRegime.values()) {
      PriceProcess process = processes.get(regime);
      if (process == null) {
        throw new IllegalArgumentException("Missing price process for regime " + regime);
      }
      this.processes.put(regime, process);
    }
    current = chain.initial(random);
  }

  static RegimeSwitchingProcess splitting(
      MarketRegimeChain chain,
      double annualDrift,
      double annualVolatility,
      RegimeLevels levels,
      RandomProvider random) {
    Map<MarketRegime, PriceProcess> processes = new EnumMap<>(MarketRegime.class);
    for (MarketRegime regime : MarketRegime.values()) {
      processes.put(
          regime,
          levels.start(
              chain.regimeDrift(regime, annualDrift, annualVolatility),
              chain.regimeVolatility(regime, annualVolatility)));
    }
    return new RegimeSwitchingProcess(chain, processes, random);
  }

  MarketRegime regime() {
    return current;
  }

  @Override
  public double logReturn(double dayFraction, RandomProvider random) {
    return processes.get(current).logReturn(dayFraction, random);
  }

  @Override
  public double dailyLogVolatility() {
    return processes.get(current).dailyLogVolatility();
  }

  @Override
  public void endSession() {
    processes.get(current).endSession();
    current = chain.next(current, random);
  }
}
