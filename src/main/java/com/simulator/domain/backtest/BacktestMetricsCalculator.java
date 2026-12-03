package com.simulator.domain.backtest;

import com.simulator.domain.model.Candle;
import java.util.List;

public final class BacktestMetricsCalculator {

  private BacktestMetricsCalculator() {}

  // equityCurve: capital valorado al cierre de cada vela, tras ejecutar las órdenes del día.
  public static BacktestMetrics calculate(
      List<Candle> candles,
      List<Trade> trades,
      List<Double> equityCurve,
      BacktestSettings settings) {
    if (candles.isEmpty()) {
      throw new IllegalArgumentException("candles must not be empty");
    }
    if (equityCurve.size() != candles.size()) {
      throw new IllegalArgumentException("equityCurve must have one value per candle");
    }
    double initialCapital = settings.initialCapital();
    double finalCapital = equityCurve.getLast();
    int winningTrades = (int) trades.stream().filter(Trade::isWinner).count();
    return new BacktestMetrics(
        initialCapital,
        finalCapital,
        finalCapital / initialCapital - 1.0,
        buyAndHoldReturn(candles, settings),
        trades.size(),
        winningTrades,
        maxDrawdown(equityCurve));
  }

  private static double buyAndHoldReturn(List<Candle> candles, BacktestSettings settings) {
    double capital = settings.initialCapital();
    double shares = settings.sharesBought(capital, candles.getFirst().open());
    return settings.proceeds(shares, candles.getLast().close()) / capital - 1.0;
  }

  // (pico − valor) / pico en lugar de 1 − valor / pico para no perder precisión por cancelación.
  private static double maxDrawdown(List<Double> equityCurve) {
    double peak = equityCurve.getFirst();
    double maxDrawdown = 0.0;
    for (double equity : equityCurve) {
      peak = Math.max(peak, equity);
      maxDrawdown = Math.max(maxDrawdown, (peak - equity) / peak);
    }
    return maxDrawdown;
  }
}
