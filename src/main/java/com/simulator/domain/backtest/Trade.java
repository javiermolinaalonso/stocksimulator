package com.simulator.domain.backtest;

import java.time.LocalDate;
import java.util.Objects;

public record Trade(
    LocalDate entryDate,
    double entryPrice,
    LocalDate exitDate,
    double exitPrice,
    double shares,
    double entryCapital,
    double exitCapital,
    boolean closedAtEnd) {

  public Trade {
    Objects.requireNonNull(entryDate, "entryDate");
    Objects.requireNonNull(exitDate, "exitDate");
    // Mismo día es válido: compra a la apertura de la última vela y cierre forzoso a su cierre.
    if (exitDate.isBefore(entryDate)) {
      throw new IllegalArgumentException("exitDate must not be before entryDate");
    }
    if (!isPositive(entryPrice)
        || !isPositive(exitPrice)
        || !isPositive(shares)
        || !isPositive(entryCapital)
        || !isPositive(exitCapital)) {
      throw new IllegalArgumentException("prices, shares and capitals must be positive");
    }
  }

  public double profit() {
    return exitCapital - entryCapital;
  }

  public double returnRate() {
    return profit() / entryCapital;
  }

  public boolean isWinner() {
    return profit() > 0;
  }

  // Se niega "> 0" en vez de comprobar "<= 0" para que NaN también se rechace.
  private static boolean isPositive(double value) {
    return value > 0;
  }
}
