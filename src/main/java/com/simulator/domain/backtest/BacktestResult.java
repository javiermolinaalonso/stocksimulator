package com.simulator.domain.backtest;

import com.simulator.domain.strategy.IndicatorLine;
import java.util.List;

public record BacktestResult(
    List<Trade> trades,
    BacktestMetrics metrics,
    List<IndicatorLine> indicators,
    List<Contribution> contributions,
    EquityCurve equity) {

  public BacktestResult {
    trades = List.copyOf(trades);
    indicators = List.copyOf(indicators);
    contributions = List.copyOf(contributions);
  }
}
