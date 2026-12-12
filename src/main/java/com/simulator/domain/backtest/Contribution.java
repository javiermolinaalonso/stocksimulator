package com.simulator.domain.backtest;

import java.time.LocalDate;
import java.util.Objects;

public record Contribution(LocalDate date, double amount) {

  public Contribution {
    Objects.requireNonNull(date, "date");
    if (!Double.isFinite(amount) || amount <= 0) {
      throw new IllegalArgumentException("amount must be finite and positive");
    }
  }
}
