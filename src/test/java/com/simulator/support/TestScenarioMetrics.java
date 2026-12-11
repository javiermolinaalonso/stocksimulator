package com.simulator.support;

import com.simulator.domain.backtest.BacktestMetrics;
import java.util.List;

// Cuatro escenarios con resultados conocidos para el resumen de la simulación de estrategias
// (#25) y su mapper (#27). Fracciones: 0.10 = 10 %. Sin aportaciones: aportado = capital inicial
// y DCA = capital x (1 + B&H).
public final class TestScenarioMetrics {

  public static final double INITIAL_CAPITAL = 10_000.0;

  // Rentabilidad +10 %, B&H +5 % (diferencia +5 puntos), 2 operaciones y 1 ganadora.
  public static final BacktestMetrics M1 = metrics(11_000.0, 0.10, 0.05, 2, 1, 0.08, 0.0, 10_500.0);

  // Rentabilidad −5 %, B&H +2 % (diferencia −7 puntos), 1 operación perdedora.
  public static final BacktestMetrics M2 =
      metrics(9_500.0, -0.05, 0.02, 1, 0, 0.12, 9_500.0, 10_200.0);

  // Sin operaciones: rentabilidad 0, B&H −3 % (diferencia +3 puntos), sin % ganadoras.
  public static final BacktestMetrics M3 =
      metrics(INITIAL_CAPITAL, 0.0, -0.03, 0, 0, 0.0, 10_000.0, 9_700.0);

  // Empate con el B&H (+20 % ambos, diferencia 0 puntos), 3 operaciones ganadoras.
  public static final BacktestMetrics M4 = metrics(12_000.0, 0.20, 0.20, 3, 3, 0.05, 0.0, 12_000.0);

  public static final List<BacktestMetrics> FOUR = List.of(M1, M2, M3, M4);

  private TestScenarioMetrics() {}

  private static BacktestMetrics metrics(
      double finalCapital,
      double totalReturn,
      double buyAndHoldReturn,
      int tradeCount,
      int winningTrades,
      double maxDrawdown,
      double uninvestedCash,
      double dcaFinalCapital) {
    return new BacktestMetrics(
        INITIAL_CAPITAL,
        finalCapital,
        totalReturn,
        buyAndHoldReturn,
        tradeCount,
        winningTrades,
        maxDrawdown,
        INITIAL_CAPITAL,
        uninvestedCash,
        dcaFinalCapital);
  }
}
