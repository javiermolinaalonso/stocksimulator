package com.simulator.domain.option;

import com.simulator.domain.engine.TradingCalendar;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

public final class OptionExpiryCalendar {

  private static final int MONTHLY_HORIZON_MONTHS = 6;
  private static final int QUARTERLY_HORIZON_YEARS = 2;
  private static final Set<Month> QUARTERLY_MONTHS =
      Set.of(Month.MARCH, Month.JUNE, Month.SEPTEMBER, Month.DECEMBER);

  private final TradingCalendar calendar;

  public OptionExpiryCalendar(TradingCalendar calendar) {
    this.calendar = Objects.requireNonNull(calendar, "calendar");
  }

  public List<LocalDate> expiries(LocalDate session) {
    Objects.requireNonNull(session, "session");
    if (!calendar.isTradingDay(session)) {
      throw new IllegalArgumentException("session must be a trading day: " + session);
    }
    LocalDate monthlyLimit = session.plusMonths(MONTHLY_HORIZON_MONTHS);
    LocalDate limit = session.plusYears(QUARTERLY_HORIZON_YEARS);

    TreeSet<LocalDate> expiries = new TreeSet<>();
    expiries.add(session);
    for (YearMonth month = YearMonth.from(session);
        !month.isAfter(YearMonth.from(limit));
        month = month.plusMonths(1)) {
      LocalDate nominal =
          month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.FRIDAY));
      boolean listed =
          !nominal.isAfter(monthlyLimit) || QUARTERLY_MONTHS.contains(month.getMonth());
      if (!nominal.isBefore(session) && !nominal.isAfter(limit) && listed) {
        // Se filtra por la fecha nominal y se desplaza después: así un festivo no cambia a qué
        // horizonte pertenece el vencimiento.
        expiries.add(
            calendar.isTradingDay(nominal) ? nominal : calendar.previousTradingDay(nominal));
      }
    }
    return List.copyOf(expiries);
  }
}
