package com.simulator.domain.backtest;

import java.util.OptionalDouble;

// Rentabilidades y drawdown como fracción (0.25 = 25 %); el paso a porcentaje es de presentación.
public record BacktestMetrics(
    double initialCapital,
    double finalCapital,
    double totalReturn,
    double buyAndHoldReturn,
    int tradeCount,
    int winningTrades,
    double maxDrawdown) {

  private static final double PERCENT = 100.0;

  public OptionalDouble winRate() {
    if (tradeCount == 0) {
      return OptionalDouble.empty();
    }
    return OptionalDouble.of((double) winningTrades / tradeCount);
  }

  public double excessReturnPoints() {
    return (totalReturn - buyAndHoldReturn) * PERCENT;
  }
}
