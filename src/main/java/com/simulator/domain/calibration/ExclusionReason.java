package com.simulator.domain.calibration;

// El orden de las constantes es el de las comprobaciones: cada contrato se cuenta bajo el primer
// motivo que incumple.
public enum ExclusionReason {
  EXPIRED("vencido"),
  ZERO_PRICE("bid o ask a cero"),
  CROSSED("bid mayor que ask"),
  WIDE_SPREAD("horquilla por encima del umbral"),
  ARBITRAGE_BOUNDS("fuera de los límites de no arbitraje"),
  VOLATILITY_OUT_OF_RANGE("IV fuera del rango del solver");

  private final String label;

  ExclusionReason(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
