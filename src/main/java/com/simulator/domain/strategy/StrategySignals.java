package com.simulator.domain.strategy;

import java.util.List;

public record StrategySignals(List<Signal> signals, List<IndicatorLine> indicators) {

  public StrategySignals {
    signals = List.copyOf(signals);
    indicators = List.copyOf(indicators);
    for (IndicatorLine indicator : indicators) {
      if (indicator.values().size() != signals.size()) {
        throw new IllegalArgumentException(
            "indicator " + indicator.label() + " must have one value per signal");
      }
    }
  }
}
