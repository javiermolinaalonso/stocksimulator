package com.simulator.domain.option;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.THURSDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.TradingCalendar;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OptionExpiryCalendarTest {

  private static final OptionExpiryCalendar WEEKDAYS =
      new OptionExpiryCalendar(TradingCalendar.weekdays());
  private static final Set<Month> QUARTERLY_MONTHS =
      Set.of(Month.MARCH, Month.JUNE, Month.SEPTEMBER, Month.DECEMBER);

  private static LocalDate d(String iso) {
    return LocalDate.parse(iso);
  }

  private static List<LocalDate> dates(String... isos) {
    return Stream.of(isos).map(LocalDate::parse).toList();
  }

  private static TradingCalendar withHolidays(LocalDate... holidays) {
    return new TradingCalendar(EnumSet.range(MONDAY, FRIDAY), Set.of(holidays));
  }

  @Test
  void lists_0dte_monthlies_and_quarterlies() {
    assertThat(WEEKDAYS.expiries(d("2026-01-15")))
        .containsExactlyElementsOf(
            dates(
                "2026-01-15",
                "2026-01-16",
                "2026-02-20",
                "2026-03-20",
                "2026-04-17",
                "2026-05-15",
                "2026-06-19",
                "2026-09-18",
                "2026-12-18",
                "2027-03-19",
                "2027-06-18",
                "2027-09-17",
                "2027-12-17"));
  }

  @Test
  void drops_expiries_already_past() {
    assertThat(WEEKDAYS.expiries(d("2026-01-20")))
        .containsExactlyElementsOf(
            dates(
                "2026-01-20",
                "2026-02-20",
                "2026-03-20",
                "2026-04-17",
                "2026-05-15",
                "2026-06-19",
                "2026-07-17",
                "2026-09-18",
                "2026-12-18",
                "2027-03-19",
                "2027-06-18",
                "2027-09-17",
                "2027-12-17"));
  }

  @Test
  void a_0dte_on_a_third_friday_appears_once() {
    assertThat(WEEKDAYS.expiries(d("2026-01-16")))
        .containsExactlyElementsOf(
            dates(
                "2026-01-16",
                "2026-02-20",
                "2026-03-20",
                "2026-04-17",
                "2026-05-15",
                "2026-06-19",
                "2026-09-18",
                "2026-12-18",
                "2027-03-19",
                "2027-06-18",
                "2027-09-17",
                "2027-12-17"));
  }

  @ParameterizedTest
  @MethodSource("monthlyHorizonEdges")
  void includes_monthly_exactly_six_months_ahead(
      String session, String expiry, boolean expected) {
    assertThat(WEEKDAYS.expiries(d(session)).contains(d(expiry))).isEqualTo(expected);
  }

  static Stream<Arguments> monthlyHorizonEdges() {
    return Stream.of(
        Arguments.of("2026-04-16", "2026-10-16", true),
        Arguments.of("2026-04-15", "2026-10-16", false));
  }

  @Test
  void includes_quarterly_exactly_two_years_ahead() {
    List<LocalDate> inclusive = WEEKDAYS.expiries(d("2026-03-17"));
    assertThat(inclusive.getLast()).isEqualTo(d("2028-03-17"));

    List<LocalDate> exclusive = WEEKDAYS.expiries(d("2026-03-16"));
    assertThat(exclusive).doesNotContain(d("2028-03-17"));
    assertThat(exclusive.getLast()).isEqualTo(d("2027-12-17"));
  }

  @Test
  void moves_an_expiry_on_a_holiday_to_the_previous_session() {
    OptionExpiryCalendar calendar =
        new OptionExpiryCalendar(withHolidays(d("2026-04-17"), d("2026-12-18")));

    assertThat(calendar.expiries(d("2026-04-01")))
        .containsExactlyElementsOf(
            dates(
                "2026-04-01",
                "2026-04-16",
                "2026-05-15",
                "2026-06-19",
                "2026-07-17",
                "2026-08-21",
                "2026-09-18",
                "2026-12-17",
                "2027-03-19",
                "2027-06-18",
                "2027-09-17",
                "2027-12-17",
                "2028-03-17"));
  }

  @Test
  void skips_consecutive_holidays() {
    OptionExpiryCalendar calendar =
        new OptionExpiryCalendar(withHolidays(d("2026-04-16"), d("2026-04-17")));

    List<LocalDate> expiries = calendar.expiries(d("2026-04-01"));

    assertThat(expiries).contains(d("2026-04-15"));
    assertThat(expiries).doesNotContain(d("2026-04-16"), d("2026-04-17"));
  }

  @Test
  void a_0dte_and_a_moved_expiry_on_the_same_session_appear_once() {
    OptionExpiryCalendar calendar = new OptionExpiryCalendar(withHolidays(d("2026-04-17")));

    List<LocalDate> expiries = calendar.expiries(d("2026-04-16"));

    assertThat(expiries.subList(0, 2)).containsExactly(d("2026-04-16"), d("2026-05-15"));
    assertThat(expiries.stream().filter(d("2026-04-16")::equals)).hasSize(1);
  }

  @Test
  void a_calendar_without_fridays_expires_on_thursdays() {
    OptionExpiryCalendar calendar =
        new OptionExpiryCalendar(new TradingCalendar(EnumSet.range(MONDAY, THURSDAY)));

    assertThat(calendar.expiries(d("2026-01-15")).subList(0, 4))
        .containsExactly(d("2026-01-15"), d("2026-02-19"), d("2026-03-19"), d("2026-04-16"));
  }

  static Stream<LocalDate> sessionsOf2026() {
    return d("2026-01-01")
        .datesUntil(d("2027-01-01"))
        .filter(day -> day.getDayOfWeek().getValue() <= FRIDAY.getValue());
  }

  @ParameterizedTest
  @MethodSource("sessionsOf2026")
  void holds_the_expiry_invariants_for_every_session_of_2026(LocalDate session) {
    List<LocalDate> expiries = WEEKDAYS.expiries(session);
    LocalDate monthlyLimit = session.plusMonths(6);

    assertThat(expiries.getFirst()).isEqualTo(session);
    assertThat(expiries).isSorted().doesNotHaveDuplicates();
    assertThat(expiries).allMatch(e -> !e.isBefore(session) && !e.isAfter(session.plusYears(2)));
    assertThat(expiries.subList(1, expiries.size()))
        .allMatch(
            e ->
                e.getDayOfWeek() == FRIDAY && e.getDayOfMonth() >= 15 && e.getDayOfMonth() <= 21);
    assertThat(expiries)
        .filteredOn(e -> e.isAfter(monthlyLimit))
        .allMatch(e -> QUARTERLY_MONTHS.contains(e.getMonth()));
    assertThat(expiries.size()).isBetween(12, 14);
  }

  @ParameterizedTest
  @MethodSource("sessionsOf2026")
  void contains_every_third_friday_within_six_months(LocalDate session) {
    List<LocalDate> expiries = WEEKDAYS.expiries(session);
    LocalDate limit = session.plusMonths(6);

    for (YearMonth month = YearMonth.from(session);
        !month.isAfter(YearMonth.from(limit));
        month = month.plusMonths(1)) {
      LocalDate thirdFriday = month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(3, FRIDAY));
      if (!thirdFriday.isBefore(session) && !thirdFriday.isAfter(limit)) {
        assertThat(expiries).contains(thirdFriday);
      }
    }
  }

  @Test
  void same_input_same_output() {
    LocalDate session = d("2026-01-15");
    OptionExpiryCalendar other = new OptionExpiryCalendar(TradingCalendar.weekdays());

    assertThat(other.expiries(session)).isEqualTo(WEEKDAYS.expiries(session));
    assertThat(WEEKDAYS.expiries(session)).isEqualTo(WEEKDAYS.expiries(session));
  }

  @Test
  void returns_an_unmodifiable_list() {
    List<LocalDate> expiries = WEEKDAYS.expiries(d("2026-01-15"));

    assertThatThrownBy(() -> expiries.add(d("2030-01-01")))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @ParameterizedTest
  @MethodSource("nonTradingSessions")
  void rejects_a_session_that_is_not_trading_day(
      OptionExpiryCalendar calendar, LocalDate session) {
    assertThatThrownBy(() -> calendar.expiries(session))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("session");
  }

  static Stream<Arguments> nonTradingSessions() {
    return Stream.of(
        Arguments.of(WEEKDAYS, d("2026-01-17")),
        Arguments.of(new OptionExpiryCalendar(withHolidays(d("2026-04-17"))), d("2026-04-17")));
  }

  @Test
  void rejects_null_calendar() {
    assertThatThrownBy(() -> new OptionExpiryCalendar(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("calendar");
  }

  @Test
  void rejects_null_session() {
    assertThatThrownBy(() -> WEEKDAYS.expiries(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("session");
  }
}
