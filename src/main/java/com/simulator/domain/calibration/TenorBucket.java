package com.simulator.domain.calibration;

public enum TenorBucket {
  UP_TO_30_DAYS("≤ 30 días"),
  DAYS_31_TO_120("31-120 días"),
  DAYS_121_TO_365("121-365 días"),
  OVER_365_DAYS("> 365 días");

  private static final long SHORT_LIMIT_DAYS = 30;
  private static final long MEDIUM_LIMIT_DAYS = 120;
  private static final long LONG_LIMIT_DAYS = 365;

  private final String label;

  TenorBucket(String label) {
    this.label = label;
  }

  public static TenorBucket of(long calendarDays) {
    if (calendarDays < 0) {
      throw new IllegalArgumentException("calendarDays must be >= 0, was " + calendarDays);
    }
    if (calendarDays <= SHORT_LIMIT_DAYS) {
      return UP_TO_30_DAYS;
    }
    if (calendarDays <= MEDIUM_LIMIT_DAYS) {
      return DAYS_31_TO_120;
    }
    if (calendarDays <= LONG_LIMIT_DAYS) {
      return DAYS_121_TO_365;
    }
    return OVER_365_DAYS;
  }

  public String label() {
    return label;
  }
}
