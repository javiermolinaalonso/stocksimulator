package com.simulator.domain.model;

import java.time.LocalDate;
import java.util.Objects;

public record Candle(
    LocalDate date, double open, double high, double low, double close, long volume) {

  public Candle {
    Objects.requireNonNull(date, "date");
    if (!isFinitePositive(open)
        || !isFinitePositive(high)
        || !isFinitePositive(low)
        || !isFinitePositive(close)) {
      throw new IllegalArgumentException("prices must be finite and positive");
    }
    if (low > Math.min(open, close) || high < Math.max(open, close)) {
      throw new IllegalArgumentException(
          "inconsistent OHLC: low <= min(open, close) <= max(open, close) <= high");
    }
    if (volume < 0) {
      throw new IllegalArgumentException("volume must be >= 0");
    }
  }

  private static boolean isFinitePositive(double value) {
    return Double.isFinite(value) && value > 0;
  }
}
