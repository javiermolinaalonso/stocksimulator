package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TradingCalendarTest {

  private static TradingCalendar weekdaysWith(LocalDate... holidays) {
    return new TradingCalendar(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), Set.of(holidays));
  }

  static Stream<Function<LocalDate, Object>> dateQueries() {
    TradingCalendar calendar = TradingCalendar.weekdays();
    return Stream.of(calendar::isTradingDay, calendar::previousTradingDay);
  }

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

  @Test
  void is_trading_day_on_a_weekday() {
    assertThat(TradingCalendar.weekdays().isTradingDay(LocalDate.of(2026, 4, 16))).isTrue();
  }

  @Test
  void is_not_trading_day_on_a_weekend() {
    assertThat(TradingCalendar.weekdays().isTradingDay(LocalDate.of(2026, 4, 18))).isFalse();
  }

  @Test
  void is_not_trading_day_on_a_holiday() {
    TradingCalendar calendar = weekdaysWith(LocalDate.of(2026, 4, 17));

    assertThat(calendar.isTradingDay(LocalDate.of(2026, 4, 17))).isFalse();
    assertThat(calendar.isTradingDay(LocalDate.of(2026, 4, 16))).isTrue();
  }

  @Test
  void next_trading_day_skips_a_holiday() {
    TradingCalendar calendar = weekdaysWith(LocalDate.of(2026, 4, 17));

    assertThat(calendar.nextTradingDay(LocalDate.of(2026, 4, 16))).isEqualTo("2026-04-20");
  }

  @Test
  void previous_trading_day_skips_the_weekend() {
    assertThat(TradingCalendar.weekdays().previousTradingDay(LocalDate.of(2026, 1, 5)))
        .isEqualTo("2026-01-02");
  }

  @Test
  void previous_trading_day_moves_back_one_day_inside_the_week() {
    assertThat(TradingCalendar.weekdays().previousTradingDay(LocalDate.of(2026, 4, 17)))
        .isEqualTo("2026-04-16");
  }

  @Test
  void previous_trading_day_skips_a_holiday() {
    TradingCalendar calendar = weekdaysWith(LocalDate.of(2026, 4, 16));

    assertThat(calendar.previousTradingDay(LocalDate.of(2026, 4, 17))).isEqualTo("2026-04-15");
  }

  @Test
  void previous_trading_day_honours_a_custom_calendar() {
    TradingCalendar calendar =
        new TradingCalendar(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY));

    assertThat(calendar.previousTradingDay(LocalDate.of(2026, 1, 9))).isEqualTo("2026-01-07");
  }

  @Test
  void a_holiday_on_a_non_trading_day_is_harmless() {
    TradingCalendar calendar = weekdaysWith(LocalDate.of(2026, 4, 18));

    assertThat(calendar.nextTradingDay(LocalDate.of(2026, 4, 17))).isEqualTo("2026-04-20");
    assertThat(calendar.isTradingDay(LocalDate.of(2026, 4, 17))).isTrue();
  }

  @Test
  void holidays_are_copied_defensively() {
    Set<LocalDate> holidays = new HashSet<>(Set.of(LocalDate.of(2026, 4, 17)));
    TradingCalendar calendar =
        new TradingCalendar(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), holidays);

    holidays.add(LocalDate.of(2026, 4, 16));

    assertThat(calendar.isTradingDay(LocalDate.of(2026, 4, 16))).isTrue();
  }

  @Test
  void rejects_null_holidays() {
    Set<DayOfWeek> days = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    assertThatThrownBy(() -> new TradingCalendar(days, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("holidays");
  }

  @ParameterizedTest
  @MethodSource("dateQueries")
  void date_queries_reject_null_date(Function<LocalDate, Object> query) {
    assertThatThrownBy(() -> query.apply(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("date");
  }
}
