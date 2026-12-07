package com.simulator.domain.backtest;

import com.simulator.domain.model.Candle;
import java.util.List;

public record ScenarioBacktest(
    int index, long seed, List<Candle> candles, BacktestResult backtest) {

  public ScenarioBacktest {
    candles = List.copyOf(candles);
  }
}
