package com.simulator.domain.backtest;

import com.simulator.domain.model.Candle;
import java.util.List;

public final class BacktestMetricsCalculator {

  private BacktestMetricsCalculator() {}

  public static BacktestMetrics calculate(
      List<Candle> candles,
      List<Trade> trades,
      AccountHistory strategy,
      List<Trade> dcaPurchases,
      AccountHistory dca,
      BacktestSettings settings) {
    if (candles.isEmpty()) {
      throw new IllegalArgumentException("candles must not be empty");
    }
    if (strategy.unitValues().size() != candles.size()
        || dca.unitValues().size() != candles.size()) {
      throw new IllegalArgumentException("unitValues must have one value per candle");
    }
    double contributedCapital = strategy.contributedCapital();
    if (contributedCapital <= 0) {
      throw new IllegalArgumentException("contributedCapital must be positive");
    }
    double finalCapital = strategy.finalCapital();
    return new BacktestMetrics(
        settings.initialCapital(),
        finalCapital,
        // Escrito como final / aportado − 1 para que sin aportaciones sea bit a bit la de siempre.
        finalCapital / contributedCapital - 1.0,
        trades.size(),
        winners(trades),
        maxDrawdown(strategy.unitValues()),
        contributedCapital,
        strategy.uninvestedCash(),
        dca.finalCapital(),
        maxDrawdown(dca.unitValues()),
        dcaPurchases.size(),
        winners(dcaPurchases));
  }

  private static int winners(List<Trade> trades) {
    return (int) trades.stream().filter(Trade::isWinner).count();
  }

  // (pico − valor) / pico en lugar de 1 − valor / pico para no perder precisión por cancelación.
  private static double maxDrawdown(List<Double> unitValues) {
    double peak = unitValues.getFirst();
    double maxDrawdown = 0.0;
    for (double unitValue : unitValues) {
      peak = Math.max(peak, unitValue);
      maxDrawdown = Math.max(maxDrawdown, (peak - unitValue) / peak);
    }
    return maxDrawdown;
  }
}
