package com.simulator.persistence.sqlite;

import static com.simulator.support.TestMarketData.id;
import static com.simulator.support.TestMarketData.imported;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.support.TestCandles;
import com.simulator.support.TestDatabase;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessException;

class SqliteEventCalendarStoreTest {

  private static final UUID APPLE = id(1);
  private static final UUID MICROSOFT = id(2);

  private static final ScheduledEvent EARNINGS =
      event(101, LocalDate.of(2025, 1, 6), ScheduledEventType.EARNINGS, 0.05);
  private static final ScheduledEvent MACRO =
      event(102, LocalDate.of(2025, 2, 3), ScheduledEventType.MACRO, 0.1234567890123);
  private static final ScheduledEvent NEWS =
      event(103, LocalDate.of(2025, 3, 10), ScheduledEventType.NEWS, 1.0);

  @TempDir Path directory;

  private TestDatabase database;
  private SqliteEventCalendarStore store;

  @BeforeEach
  void openDatabase() {
    database = TestDatabase.open(directory);
    store = database.eventStore();
    database.store().save(imported(APPLE, "AAPL"));
    database.store().save(imported(MICROSOFT, "MSFT"));
  }

  private static ScheduledEvent event(
      long sequence, LocalDate date, ScheduledEventType type, double move) {
    return new ScheduledEvent(id(sequence), date, type, move);
  }

  private static long bits(double value) {
    return Double.doubleToRawLongBits(value);
  }

  @Test
  void starts_empty() {
    assertThat(store.findAll()).isEmpty();
  }

  @Test
  void replace_then_find_all_round_trips_bit_for_bit() {
    store.replace(APPLE, List.of(EARNINGS, MACRO));

    Map<UUID, List<ScheduledEvent>> all = store.findAll();

    assertThat(all).containsOnlyKeys(APPLE);
    assertThat(all.get(APPLE)).containsExactly(EARNINGS, MACRO);
    assertThat(bits(all.get(APPLE).get(0).expectedMove())).isEqualTo(bits(0.05));
    assertThat(bits(all.get(APPLE).get(1).expectedMove())).isEqualTo(bits(0.1234567890123));
  }

  @Test
  void returns_events_ordered_by_date_whatever_the_insertion_order() {
    store.replace(APPLE, List.of(NEWS, EARNINGS, MACRO));

    assertThat(store.findAll().get(APPLE)).containsExactly(EARNINGS, MACRO, NEWS);
  }

  @Test
  void keeps_the_upper_bound_of_the_expected_move() {
    store.replace(APPLE, List.of(NEWS));

    assertThat(bits(store.findAll().get(APPLE).getFirst().expectedMove())).isEqualTo(bits(1.0));
  }

  @ParameterizedTest
  @EnumSource(ScheduledEventType.class)
  void round_trips_every_event_type(ScheduledEventType type) {
    ScheduledEvent saved = event(7, LocalDate.of(2025, 5, 5), type, 0.02);

    store.replace(APPLE, List.of(saved));

    assertThat(store.findAll().get(APPLE)).containsExactly(saved);
  }

  @Test
  void accepts_two_events_of_different_type_on_the_same_day() {
    LocalDate day = LocalDate.of(2025, 4, 1);
    ScheduledEvent earnings = event(1, day, ScheduledEventType.EARNINGS, 0.05);
    ScheduledEvent macro = event(2, day, ScheduledEventType.MACRO, 0.03);

    store.replace(APPLE, List.of(earnings, macro));

    assertThat(store.findAll().get(APPLE)).containsExactlyInAnyOrder(earnings, macro);
  }

  @Test
  void replace_overwrites_only_that_asset() {
    store.replace(APPLE, List.of(EARNINGS, MACRO));
    store.replace(MICROSOFT, List.of(NEWS));

    ScheduledEvent other = event(104, LocalDate.of(2025, 4, 7), ScheduledEventType.CORPORATE, 0.07);

    store.replace(APPLE, List.of(other));

    assertThat(store.findAll().get(APPLE)).containsExactly(other);
    assertThat(store.findAll().get(MICROSOFT)).containsExactly(NEWS);
    assertThat(database.countRows("scheduled_event")).isEqualTo(2);
  }

  @Test
  void replace_with_a_changed_event_updates_it_in_place() {
    ScheduledEvent edited =
        new ScheduledEvent(EARNINGS.id(), EARNINGS.date(), EARNINGS.type(), 0.2);
    store.replace(APPLE, List.of(EARNINGS));

    store.replace(APPLE, List.of(edited));

    assertThat(store.findAll().get(APPLE)).containsExactly(edited);
    assertThat(database.countRows("scheduled_event")).isEqualTo(1);
  }

  @Test
  void replace_with_empty_removes_its_rows() {
    store.replace(APPLE, List.of(EARNINGS, MACRO));

    store.replace(APPLE, List.of());

    assertThat(database.countRows("scheduled_event")).isZero();
    assertThat(store.findAll()).doesNotContainKey(APPLE);
  }

  @Test
  void replace_with_empty_on_an_asset_without_events_is_harmless() {
    store.replace(APPLE, List.of());

    assertThat(store.findAll()).isEmpty();
  }

  @Test
  void unknown_asset_is_absent_from_find_all() {
    store.replace(APPLE, List.of(EARNINGS));

    assertThat(store.findAll()).doesNotContainKey(id(99));
  }

  @Test
  void events_survive_reopening_the_database() {
    store.replace(APPLE, List.of(EARNINGS, MACRO));
    store.replace(MICROSOFT, List.of(NEWS));

    Map<UUID, List<ScheduledEvent>> reopened = TestDatabase.open(directory).eventStore().findAll();

    assertThat(reopened).containsOnlyKeys(APPLE, MICROSOFT);
    assertThat(reopened.get(APPLE)).containsExactly(EARNINGS, MACRO);
    assertThat(reopened.get(MICROSOFT)).containsExactly(NEWS);
  }

  @Test
  void reimporting_the_ticker_keeps_its_events() {
    store.replace(APPLE, List.of(EARNINGS));

    database
        .store()
        .save(imported(APPLE, "AAPL", TestCandles.onDates(50.0, LocalDate.of(2025, 2, 3))));

    assertThat(store.findAll().get(APPLE)).containsExactly(EARNINGS);
    assertThat(database.countRows("real_ticker")).isEqualTo(2);
    assertThat(database.countRows("real_ticker_candle")).isEqualTo(5);
  }

  @Test
  void replace_is_atomic() {
    store.replace(APPLE, List.of(EARNINGS, MACRO));
    ScheduledEvent clash = event(101, LocalDate.of(2025, 6, 2), ScheduledEventType.NEWS, 0.01);

    assertThatThrownBy(() -> store.replace(APPLE, List.of(NEWS, clash, clash)))
        .isInstanceOf(DataAccessException.class);

    assertThat(store.findAll().get(APPLE)).containsExactly(EARNINGS, MACRO);
    assertThat(database.countRows("scheduled_event")).isEqualTo(2);
  }

  @Test
  void replace_rejects_an_id_already_used_by_another_asset() {
    store.replace(APPLE, List.of(EARNINGS));

    assertThatThrownBy(() -> store.replace(MICROSOFT, List.of(EARNINGS)))
        .isInstanceOf(DataAccessException.class);

    assertThat(store.findAll()).containsOnlyKeys(APPLE);
  }

  @Test
  void unknown_type_on_load_fails_clearly() {
    database
        .jdbc()
        .sql(
            "INSERT INTO scheduled_event (id, ticker_id, date, type, expected_move)"
                + " VALUES (?, ?, '2025-01-06', 'FOO', 0.05)")
        .param(id(555).toString())
        .param(APPLE.toString())
        .update();

    assertThatThrownBy(() -> store.findAll())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(id(555).toString());
  }

  @Test
  void v2_migration_keeps_the_data_of_a_v1_database() {
    Path legacy = directory.resolve("legacy");
    legacy.toFile().mkdirs();
    TestDatabase v1 = TestDatabase.openUpTo(legacy, "1");
    v1.store().save(imported(APPLE, "AAPL"));
    long tickers = v1.countRows("real_ticker");
    long candles = v1.countRows("real_ticker_candle");

    TestDatabase v2 = TestDatabase.open(legacy);

    assertThat(v2.countRows("real_ticker")).isEqualTo(tickers).isEqualTo(1);
    assertThat(v2.countRows("real_ticker_candle")).isEqualTo(candles).isPositive();
    assertThat(v2.store().findAll()).containsExactly(imported(APPLE, "AAPL"));
    assertThat(v2.countRows("scheduled_event")).isZero();
  }
}
