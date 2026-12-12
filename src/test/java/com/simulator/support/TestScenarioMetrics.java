package com.simulator.support;

import com.simulator.domain.backtest.BacktestMetrics;
import java.util.List;

// Cuatro escenarios con resultados conocidos para el resumen de la simulación de estrategias
// (#25) y su mapper (#27). Fracciones: 0.10 = 10 %. Sin aportaciones: aportado = capital inicial
// y DCA = capital x (1 + rentabilidad DCA). El DCA hace 1 compra, ganadora si su rentabilidad es
// > 0; su drawdown es 0.06, 0.10, 0.15 y 0.04 en M1..M4.
public final class TestScenarioMetrics {

  public static final double INITIAL_CAPITAL = 10_000.0;

  // Rentabilidad +10 %, DCA 10 500 (+5 %), final − DCA = +500, 2 operaciones y 1 ganadora.
  public static final BacktestMetrics M1 =
      metrics(11_000.0, 0.10, 2, 1, 0.08, 0.0, 10_500.0, 0.06, 1, 1);

  // Rentabilidad −5 %, DCA 10 200 (+2 %), final − DCA = −700, 1 operación perdedora.
  public static final BacktestMetrics M2 =
      metrics(9_500.0, -0.05, 1, 0, 0.12, 9_500.0, 10_200.0, 0.10, 1, 1);

  // Sin operaciones: rentabilidad 0, DCA 9 700 (−3 %), final − DCA = +300, sin % ganadoras.
  public static final BacktestMetrics M3 =
      metrics(INITIAL_CAPITAL, 0.0, 0, 0, 0.0, 10_000.0, 9_700.0, 0.15, 1, 0);

  // Rentabilidad +20 %, empate con el DCA en 12 000, 3 operaciones ganadoras.
  public static final BacktestMetrics M4 =
      metrics(12_000.0, 0.20, 3, 3, 0.05, 0.0, 12_000.0, 0.04, 1, 1);

  public static final List<BacktestMetrics> FOUR = List.of(M1, M2, M3, M4);

  private TestScenarioMetrics() {}

  private static BacktestMetrics metrics(
      double finalCapital,
      double totalReturn,
      int tradeCount,
      int winningTrades,
      double maxDrawdown,
      double uninvestedCash,
      double dcaFinalCapital,
      double dcaMaxDrawdown,
      int dcaTradeCount,
      int dcaWinningTrades) {
    return new BacktestMetrics(
        INITIAL_CAPITAL,
        finalCapital,
        totalReturn,
        tradeCount,
        winningTrades,
        maxDrawdown,
        INITIAL_CAPITAL,
        uninvestedCash,
        dcaFinalCapital,
        dcaMaxDrawdown,
        dcaTradeCount,
        dcaWinningTrades);
  }
}
