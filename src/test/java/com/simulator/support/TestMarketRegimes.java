package com.simulator.support;

import com.simulator.domain.engine.MarketRegimeChain;
import com.simulator.domain.engine.RegimeSpec;
import java.util.List;

/**
 * Números de «gran capitalización» del plan de #59, en el orden de {@code MarketRegime.values()}.
 */
public final class TestMarketRegimes {

  public static final int CALM_BULL_DURATION = 189;
  public static final int SIDEWAYS_DURATION = 105;
  public static final int VOLATILE_BEAR_DURATION = 63;

  private TestMarketRegimes() {}

  public static List<RegimeSpec> specs() {
    return specs(VOLATILE_BEAR_DURATION);
  }

  public static List<RegimeSpec> specs(int volatileBearDuration) {
    return List.of(
        new RegimeSpec(CALM_BULL_DURATION, 0.8, 0.4),
        new RegimeSpec(SIDEWAYS_DURATION, 1.0, 0.0),
        new RegimeSpec(volatileBearDuration, 1.8, -1.2));
  }

  public static List<List<Double>> exitShares() {
    return List.of(List.of(0.0, 0.7, 0.3), List.of(0.6, 0.0, 0.4), List.of(0.3, 0.7, 0.0));
  }

  public static MarketRegimeChain chain() {
    return new MarketRegimeChain(specs(), exitShares());
  }

  public static MarketRegimeChain chainWithVolatileBearDuration(int sessions) {
    return new MarketRegimeChain(specs(sessions), exitShares());
  }
}
