package com.simulator.support;

import com.simulator.domain.forecast.PriceInterval;
import com.simulator.domain.forecast.range.RangeOutcome;
import java.time.LocalDate;

/** Resultados de corte hechos a mano: cierre 100, banda interior [95, 105] y exterior [90, 110]. */
public final class TestRangeOutcomes {

  private static final int EXPIRY_DAYS = 5;

  private int cutIndex;
  private LocalDate cutDate;
  private LocalDate expiryDate;
  private double cutClose = 100;
  private PriceInterval inner = new PriceInterval(95, 105);
  private PriceInterval outer = new PriceInterval(90, 110);
  private double finalClose = 100;
  private Double lowest;
  private Double highest;
  private double recentVolatility = 0.2;

  private TestRangeOutcomes() {}

  public static TestRangeOutcomes outcome() {
    return new TestRangeOutcomes();
  }

  public static RangeOutcome endingAt(double finalClose) {
    return outcome().finalClose(finalClose).build();
  }

  public TestRangeOutcomes index(int value) {
    cutIndex = value;
    return this;
  }

  public TestRangeOutcomes date(LocalDate value) {
    cutDate = value;
    return this;
  }

  public TestRangeOutcomes expiry(LocalDate value) {
    expiryDate = value;
    return this;
  }

  public TestRangeOutcomes cutClose(double value) {
    cutClose = value;
    return this;
  }

  public TestRangeOutcomes inner(double lower, double upper) {
    inner = new PriceInterval(lower, upper);
    return this;
  }

  public TestRangeOutcomes outer(double lower, double upper) {
    outer = new PriceInterval(lower, upper);
    return this;
  }

  public TestRangeOutcomes finalClose(double value) {
    finalClose = value;
    return this;
  }

  // Sin llamarlo, los extremos son el recorrido entre el cierre del corte y el final.
  public TestRangeOutcomes extremes(double low, double high) {
    lowest = low;
    highest = high;
    return this;
  }

  public TestRangeOutcomes volatility(double value) {
    recentVolatility = value;
    return this;
  }

  public RangeOutcome build() {
    LocalDate date = cutDate != null ? cutDate : TestSimulations.START.plusDays(cutIndex);
    return new RangeOutcome(
        cutIndex,
        date,
        expiryDate != null ? expiryDate : date.plusDays(EXPIRY_DAYS),
        cutClose,
        inner,
        outer,
        finalClose,
        lowest != null ? lowest : Math.min(cutClose, finalClose),
        highest != null ? highest : Math.max(cutClose, finalClose),
        recentVolatility);
  }
}
