package com.simulator.domain.strategy;

import com.simulator.domain.model.Candle;
import java.util.List;

public interface TradingStrategy {

  StrategyDescriptor descriptor();

  StrategySignals evaluate(List<Candle> candles, StrategyParameters parameters);

  default SignalExecution execution() {
    return SignalExecution.NEXT_OPEN;
  }
}
