package com.simulator.domain.option;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class TimeToExpiry {

  public static final double DAYS_PER_YEAR = 365.0;

  private TimeToExpiry() {}

  public static double years(LocalDate session, LocalDate expiry, double remainingSessionFraction) {
    Objects.requireNonNull(session, "session");
    Objects.requireNonNull(expiry, "expiry");
    if (expiry.isBefore(session)) {
      throw new InvalidOptionParametersException(
          "El vencimiento " + expiry + " es anterior a la sesión " + session);
    }
    // La negación rechaza también NaN, que falla ambas comparaciones.
    if (!(remainingSessionFraction >= 0 && remainingSessionFraction <= 1)) {
      throw new InvalidOptionParametersException(
          "La fracción de sesión restante debe estar entre 0 y 1: " + remainingSessionFraction);
    }
    // Días naturales y un único año de 365 días (también el bisiesto): el cierre de hoy y la
    // apertura del día natural siguiente dan el mismo T, y el 0DTE al cierre vale exactamente 0.
    long calendarDays = ChronoUnit.DAYS.between(session, expiry);
    return (calendarDays + remainingSessionFraction) / DAYS_PER_YEAR;
  }
}
