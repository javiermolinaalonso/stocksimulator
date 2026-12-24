package com.simulator.domain.forecast.range;

public record RangeIntervals(int inner, int outer) {

  public RangeIntervals {
    if (inner < 1 || outer > 99 || inner >= outer) {
      throw new IllegalArgumentException(
          "intervals must satisfy 1 <= inner < outer <= 99: " + inner + ", " + outer);
    }
  }

  /** Fracción de casos que caería en la posición si la distribución prevista fuese la real. */
  public double expectedShare(RangePosition position) {
    return switch (position) {
      case INSIDE_INNER -> inner / 100.0;
      case OUTER_ONLY -> (outer - inner) / 100.0;
      case BELOW, ABOVE -> (100 - outer) / 200.0;
    };
  }
}
