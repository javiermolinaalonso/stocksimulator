package com.simulator.support;

import com.simulator.domain.backtest.BacktestMetrics;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.Contribution;
import com.simulator.domain.backtest.EquityCurve;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.strategy.IndicatorLine;
import java.util.List;

public final class TestBacktestResults {

  private TestBacktestResults() {}

  public static BacktestResult of(
      List<Trade> trades, BacktestMetrics metrics, List<IndicatorLine> indicators) {
    return new BacktestResult(
        trades,
        metrics,
        indicators,
        List.of(new Contribution(TestSimulations.START, metrics.initialCapital())),
        new EquityCurve(
            List.of(metrics.finalCapital()),
            List.of(metrics.dcaFinalCapital()),
            List.of(metrics.contributedCapital())));
  }
}
