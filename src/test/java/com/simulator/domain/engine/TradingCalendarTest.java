package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TradingCalendarTest {

  @Test
  void rejects_null_trading_days() {
    assertThatThrownBy(() -> new TradingCalendar(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("tradingDays");
  }

  @Test
  void rejects_empty_trading_days() {
    assertThatThrownBy(() -> new TradingCalendar(Set.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("tradingDays");
  }

  @Test
  void skips_the_weekend() {
    TradingCalendar calendar = TradingCalendar.weekdays();

    assertThat(calendar.nextTradingDay(LocalDate.of(2026, 1, 2))).isEqualTo("2026-01-05");
  }

  @Test
  void advances_one_day_inside_the_week() {
    TradingCalendar calendar = TradingCalendar.weekdays();

    assertThat(calendar.nextTradingDay(LocalDate.of(2026, 1, 5))).isEqualTo("2026-01-06");
  }

  @Test
  void honours_a_custom_calendar() {
    TradingCalendar calendar =
        new TradingCalendar(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY));

    assertThat(calendar.nextTradingDay(LocalDate.of(2026, 1, 5))).isEqualTo("2026-01-07");
  }

  @Test
  void rejects_null_date() {
    assertThatThrownBy(() -> TradingCalendar.weekdays().nextTradingDay(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("date");
  }
}
