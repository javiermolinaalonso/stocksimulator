package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.Objects;

public enum ExpiryTenor {
  ZERO_DTE,
  MONTHLY,
  QUARTERLY;

  private static final int MONTHLY_HORIZON_MONTHS = 6;

  public static ExpiryTenor of(LocalDate session, LocalDate expiry) {
    Objects.requireNonNull(session, "session");
    Objects.requireNonNull(expiry, "expiry");
    if (expiry.isBefore(session)) {
      throw new IllegalArgumentException(
          "expiry " + expiry + " must not be before session " + session);
    }
    if (expiry.equals(session)) {
      return ZERO_DTE;
    }
    // plusMonths recorta a fin de mes (31 ago + 6 meses = 28 feb), igual que el calendario.
    return expiry.isAfter(session.plusMonths(MONTHLY_HORIZON_MONTHS)) ? QUARTERLY : MONTHLY;
  }
}
