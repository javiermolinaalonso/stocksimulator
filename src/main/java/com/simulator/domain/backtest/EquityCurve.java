package com.simulator.domain.backtest;

import java.util.List;

// Un valor por vela y serie: estrategia y DCA a mercado al cierre, y capital aportado acumulado.
// El último punto de cada serie coincide con las métricas finales.
public record EquityCurve(List<Double> strategy, List<Double> dca, List<Double> contributed) {

  public EquityCurve {
    if (strategy.size() != dca.size() || dca.size() != contributed.size()) {
      throw new IllegalArgumentException("equity series must have the same size");
    }
    strategy = List.copyOf(strategy);
    dca = List.copyOf(dca);
    contributed = List.copyOf(contributed);
  }
}
