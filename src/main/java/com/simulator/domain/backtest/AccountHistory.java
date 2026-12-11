package com.simulator.domain.backtest;

import java.util.List;

// unitValues: valor de la participación al cierre de cada vela; sin aportaciones es la equity.
// uninvestedCash: efectivo tras las órdenes de la última sesión, antes del cierre forzoso.
public record AccountHistory(
    List<Double> unitValues,
    double finalCapital,
    double contributedCapital,
    double uninvestedCash) {

  public AccountHistory {
    unitValues = List.copyOf(unitValues);
  }
}
