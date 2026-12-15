package com.simulator.domain.engine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public final class TradingCalendar {

  private final Set<DayOfWeek> tradingDays;
  private final Set<LocalDate> holidays;

  public TradingCalendar(Set<DayOfWeek> tradingDays) {
    this(tradingDays, Set.of());
  }

  public TradingCalendar(Set<DayOfWeek> tradingDays, Set<LocalDate> holidays) {
    Objects.requireNonNull(tradingDays, "tradingDays");
    Objects.requireNonNull(holidays, "holidays");
    if (tradingDays.isEmpty()) {
      throw new IllegalArgumentException("tradingDays must not be empty");
    }
    this.tradingDays = Set.copyOf(tradingDays);
    this.holidays = Set.copyOf(holidays);
  }

  public static TradingCalendar weekdays() {
    return new TradingCalendar(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
  }

  public boolean isTradingDay(LocalDate date) {
    Objects.requireNonNull(date, "date");
    return tradingDays.contains(date.getDayOfWeek()) && !holidays.contains(date);
  }

  public LocalDate nextTradingDay(LocalDate date) {
    Objects.requireNonNull(date, "date");
    LocalDate next = date.plusDays(1);
    while (!isTradingDay(next)) {
      next = next.plusDays(1);
    }
    return next;
  }

  public LocalDate previousTradingDay(LocalDate date) {
    Objects.requireNonNull(date, "date");
    LocalDate previous = date.minusDays(1);
    while (!isTradingDay(previous)) {
      previous = previous.minusDays(1);
    }
    return previous;
  }
}
