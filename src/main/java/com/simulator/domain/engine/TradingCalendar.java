package com.simulator.domain.engine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public final class TradingCalendar {

  private final Set<DayOfWeek> tradingDays;

  public TradingCalendar(Set<DayOfWeek> tradingDays) {
    Objects.requireNonNull(tradingDays, "tradingDays");
    if (tradingDays.isEmpty()) {
      throw new IllegalArgumentException("tradingDays must not be empty");
    }
    this.tradingDays = Set.copyOf(tradingDays);
  }

  public static TradingCalendar weekdays() {
    return new TradingCalendar(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
  }

  public LocalDate nextTradingDay(LocalDate date) {
    Objects.requireNonNull(date, "date");
    LocalDate next = date.plusDays(1);
    while (!tradingDays.contains(next.getDayOfWeek())) {
      next = next.plusDays(1);
    }
    return next;
  }
}
