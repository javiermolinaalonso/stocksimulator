package com.simulator.domain.backtest;

import java.util.OptionalDouble;

// Rentabilidades y drawdown como fracción (0.25 = 25 %); el paso a porcentaje es de presentación.
public record BacktestMetrics(
    double initialCapital,
    double finalCapital,
    double totalReturn,
    int tradeCount,
    int winningTrades,
    double maxDrawdown,
    double contributedCapital,
    double uninvestedCash,
    // Sin aportaciones el DCA compra todo en el primer open y mantiene.
    double dcaFinalCapital,
    double dcaMaxDrawdown,
    int dcaTradeCount,
    int dcaWinningTrades) {

  public OptionalDouble winRate() {
    if (tradeCount == 0) {
      return OptionalDouble.empty();
    }
    return OptionalDouble.of((double) winningTrades / tradeCount);
  }

  public double profit() {
    return finalCapital - contributedCapital;
  }

  public double dcaReturn() {
    return dcaFinalCapital / contributedCapital - 1.0;
  }

  public double dcaProfit() {
    return dcaFinalCapital - contributedCapital;
  }

  // Sin Optional: el DCA siempre hace al menos una compra, así que nunca divide entre cero.
  public double dcaWinRate() {
    return (double) dcaWinningTrades / dcaTradeCount;
  }

  public double dcaDifference() {
    return finalCapital - dcaFinalCapital;
  }
}
