package com.simulator.domain.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.support.TestCandles;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class BaseEventCalendarTest {

  private static final LocalDate MONDAY = LocalDate.of(2026, 1, 5);
  private static final int SESSIONS = 300;
  private static final TradingCalendar WEEKDAYS = TradingCalendar.weekdays();

  private final BaseEventCalendar base = baseCalendar(WEEKDAYS);

  private static BaseEventCalendar baseCalendar(TradingCalendar calendar) {
    return new BaseEventCalendar(
        EarningsCalendarParameters.standard(), calendar, new OptionExpiryCalendar(calendar));
  }

  private static PriceModelSettings profiled(String profileId) {
    return TestSimulations.gbm(0.08, 0.25).withAssetProfile(profileId);
  }

  private static SimulationResult simulation(
      UUID id, long seed, int paths, int days, double price, PriceModelSettings model) {
    var config = new SimulationConfig("ACME", MONDAY, days, paths, seed, price, model);
    return TestSimulations.engine().simulate(id, config);
  }

  private static SimulationResult stock(UUID id) {
    return simulation(id, TestSimulations.SEED, 1, SESSIONS, 100.0, profiled("large-cap"));
  }

  private static SimulationResult shortStock(UUID id, int days) {
    return simulation(id, 1L, 1, days, 100.0, profiled("large-cap"));
  }

  // El motor avanza al siguiente día hábil antes de la primera vela: con inicio en viernes la
  // primera vela es el lunes MONDAY.
  private static SimulationResult shortStockFromFriday(UUID id, int days) {
    var config =
        new SimulationConfig(
            "ACME", MONDAY.minusDays(3), days, 1, 1L, 100.0, profiled("large-cap"));
    return TestSimulations.engine().simulate(id, config);
  }

  private static List<LocalDate> dates(SimulationResult result) {
    return result.paths().getFirst().candles().stream().map(Candle::date).toList();
  }

  private static LocalDate advance(TradingCalendar calendar, LocalDate from, int sessions) {
    var date = from;
    for (int i = 0; i < sessions; i++) {
      date = calendar.nextTradingDay(date);
    }
    return date;
  }

  // Sesión de índice i contando desde la primera vela, también más allá del final de la serie.
  private static LocalDate sessionAt(TradingCalendar calendar, List<LocalDate> dates, int i) {
    return i < dates.size()
        ? dates.get(i)
        : advance(calendar, dates.getLast(), i - dates.size() + 1);
  }

  private static int sessionsBetween(TradingCalendar calendar, LocalDate from, LocalDate to) {
    int count = 0;
    for (var date = from; date.isBefore(to); date = calendar.nextTradingDay(date)) {
      count++;
    }
    return count;
  }

  private static List<LocalDate> eventDates(EventCalendar calendar) {
    return calendar.events().stream().map(ScheduledEvent::date).toList();
  }

  private static void assertSpacing(TradingCalendar calendar, List<LocalDate> events, int gap) {
    assertThat(events.size()).isGreaterThan(2);
    for (int i = 1; i < events.size(); i++) {
      assertThat(sessionsBetween(calendar, events.get(i - 1), events.get(i))).isEqualTo(gap);
    }
  }

  @Test
  void stock_gets_earnings_every_63_sessions_from_the_offset_of_its_id() {
    var result = stock(new UUID(0, 5));
    var dates = dates(result);

    var inSeries =
        base.of(result).events().stream().filter(e -> !e.date().isAfter(dates.getLast())).toList();

    assertThat(inSeries)
        .extracting(ScheduledEvent::date)
        .containsExactly(
            dates.get(5), dates.get(68), dates.get(131), dates.get(194), dates.get(257));
    assertThat(inSeries)
        .allSatisfy(e -> {
          assertThat(e.type()).isEqualTo(ScheduledEventType.EARNINGS);
          assertThat(e.expectedMove()).isEqualTo(0.05);
        });
  }

  static Stream<Arguments> offsets() {
    return Stream.of(
        Arguments.of(0L, 0L, 0),
        Arguments.of(0L, 62L, 62),
        Arguments.of(0L, 63L, 0),
        Arguments.of(0L, 64L, 1),
        Arguments.of(0L, -1L, 62),
        Arguments.of(1L, 0L, 1));
  }

  @ParameterizedTest
  @MethodSource("offsets")
  void offset_comes_from_the_id(long most, long least, int offset) {
    var result = stock(new UUID(most, least));

    assertThat(base.of(result).events().getFirst().date()).isEqualTo(dates(result).get(offset));
  }

  @Test
  void different_ids_give_different_offsets() {
    var first = base.of(stock(new UUID(0, 7))).events().getFirst().date();
    var second = base.of(stock(new UUID(0, 8))).events().getFirst().date();

    assertThat(first).isNotEqualTo(second);
  }

  @Test
  void continues_past_the_last_candle_until_the_last_listed_expiry() {
    var result = stock(new UUID(0, 5));
    var dates = dates(result);
    var lastExpiry = new OptionExpiryCalendar(WEEKDAYS).expiries(dates.getLast()).getLast();

    var events = eventDates(base.of(result));

    assertThat(events.getLast()).isAfter(dates.getLast()).isBeforeOrEqualTo(lastExpiry);
    assertThat(advance(WEEKDAYS, events.getLast(), 63)).isAfter(lastExpiry);
    assertSpacing(WEEKDAYS, events, 63);
  }

  @Test
  void events_fall_on_trading_days_and_skip_holidays_after_the_series() {
    var result = stock(new UUID(0, 5));
    var holiday = WEEKDAYS.nextTradingDay(dates(result).getLast());
    var calendar =
        new TradingCalendar(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), Set.of(holiday));

    var events = eventDates(baseCalendar(calendar).of(result));

    assertThat(events).isNotEmpty().allMatch(calendar::isTradingDay);
    assertSpacing(calendar, events, 63);
  }

  @ParameterizedTest
  @ValueSource(strings = {"global-index", "sector-index"})
  void indices_have_no_base_calendar(String profileId) {
    var result =
        simulation(new UUID(0, 5), TestSimulations.SEED, 1, SESSIONS, 100.0, profiled(profileId));

    assertThat(base.of(result)).isEqualTo(EventCalendar.empty());
  }

  @Test
  void stocks_without_profile_are_stocks() {
    var small =
        simulation(new UUID(0, 5), TestSimulations.SEED, 1, SESSIONS, 100.0, profiled("small-cap"));
    var gbm =
        simulation(
            new UUID(0, 5),
            TestSimulations.SEED,
            1,
            SESSIONS,
            100.0,
            TestSimulations.gbm(0.08, 0.25));

    assertThat(gbm.config().model().assetProfile()).isEmpty();
    assertThat(base.of(small).events()).isNotEmpty();
    assertThat(base.of(gbm)).isEqualTo(base.of(small));
  }

  @Test
  void imported_assets_have_no_base_calendar() {
    var imported = TestMarketData.imported(new UUID(0, 5), "AAPL", TestCandles.flat(600, 100.0));

    assertThat(imported.origin()).isInstanceOf(AssetOrigin.Imported.class);
    assertThat(base.of(imported)).isEqualTo(EventCalendar.empty());
  }

  @Test
  void same_asset_same_calendar() {
    var result = stock(new UUID(3, 9));

    assertThat(base.of(result)).isEqualTo(base.of(result));
  }

  @Test
  void does_not_depend_on_seed_prices_or_paths() {
    var id = new UUID(0, 11);
    var reference = stock(id);
    var other = simulation(id, 7L, 3, SESSIONS, 250.0, profiled("large-cap"));

    assertThat(dates(other)).isEqualTo(dates(reference));
    assertThat(base.of(other)).isEqualTo(base.of(reference));
  }

  @Test
  void base_event_ids_are_deterministic_and_unique() {
    var id = new UUID(0, 5);
    var events = base.of(stock(id)).events();
    var otherAsset = base.of(stock(new UUID(5, 0))).events();

    for (var event : events) {
      var name = id + "/EARNINGS/" + event.date();
      assertThat(event.id())
          .isEqualTo(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
    }
    assertThat(events).extracting(ScheduledEvent::id).doesNotHaveDuplicates();
    assertThat(otherAsset)
        .extracting(ScheduledEvent::date)
        .isEqualTo(events.stream().map(ScheduledEvent::date).toList());
    assertThat(otherAsset)
        .extracting(ScheduledEvent::id)
        .doesNotContainAnyElementsOf(events.stream().map(ScheduledEvent::id).toList());
  }

  @Test
  void custom_parameters() {
    var parameters =
        new EarningsCalendarParameters(
            21, 0.08, EarningsCalendarParameters.standard().indexProfileIds());
    var custom = new BaseEventCalendar(parameters, WEEKDAYS, new OptionExpiryCalendar(WEEKDAYS));

    var events = custom.of(stock(new UUID(0, 5))).events();

    assertThat(custom.parameters()).isEqualTo(parameters);
    assertThat(events).allSatisfy(e -> assertThat(e.expectedMove()).isEqualTo(0.08));
    assertSpacing(WEEKDAYS, events.stream().map(ScheduledEvent::date).toList(), 21);
  }

  @Test
  void short_series_counts_the_offset_over_the_extended_sessions() {
    var result = shortStockFromFriday(new UUID(0, 62), 3);

    assertThat(dates(result)).containsExactly(MONDAY, MONDAY.plusDays(1), MONDAY.plusDays(2));
    assertThat(base.of(result).events().getFirst().date()).isEqualTo(LocalDate.of(2026, 4, 1));
  }

  @Test
  void short_series_skips_holidays_while_counting_extended_sessions() {
    var calendar =
        new TradingCalendar(
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), Set.of(LocalDate.of(2026, 1, 9)));

    var events = baseCalendar(calendar).of(shortStockFromFriday(new UUID(0, 62), 3)).events();

    assertThat(events.getFirst().date()).isEqualTo(LocalDate.of(2026, 4, 2));
  }

  @Test
  void series_of_exactly_one_interval_has_the_second_event_in_the_extension() {
    var result = shortStock(new UUID(0, 0), 63);
    var dates = dates(result);

    var events = eventDates(base.of(result));

    assertThat(events.get(0)).isEqualTo(dates.getFirst());
    assertThat(events.get(1)).isEqualTo(advance(WEEKDAYS, dates.getLast(), 1));
  }

  @Test
  void offset_62_on_a_series_of_63_sessions_falls_on_the_last_candle() {
    var result = shortStock(new UUID(0, 62), 63);
    var dates = dates(result);

    var events = eventDates(base.of(result));

    assertThat(events.get(0)).isEqualTo(dates.getLast());
    assertThat(events.get(1)).isEqualTo(sessionAt(WEEKDAYS, dates, 125));
  }
}
