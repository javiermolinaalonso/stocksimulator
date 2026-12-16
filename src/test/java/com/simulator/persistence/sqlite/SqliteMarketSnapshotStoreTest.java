package com.simulator.persistence.sqlite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.option.OptionType;
import com.simulator.support.TestDatabase;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;

class SqliteMarketSnapshotStoreTest {

  private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
  private static final MarketOptionQuote PUT =
      new MarketOptionQuote(OptionType.PUT, 690, LocalDate.of(2026, 12, 18), 8.20, 8.42);
  private static final MarketOptionQuote CALL =
      new MarketOptionQuote(OptionType.CALL, 690, LocalDate.of(2027, 3, 19), 31.59, 31.75);

  @TempDir Path directory;

  private TestDatabase database;
  private SqliteMarketSnapshotStore store;

  @BeforeEach
  void setUp() {
    database = TestDatabase.open(directory);
    store = new SqliteMarketSnapshotStore(database.jdbc(), database.transactions());
  }

  private static MarketSnapshot snapshot(
      String symbol, double spot, Double dividend, MarketOptionQuote... contracts) {
    return new MarketSnapshot(symbol, DAY, spot, dividend, List.of(contracts));
  }

  @Test
  void saves_and_reads_a_snapshot() {
    MarketSnapshot spy = snapshot("SPY", 681.5, 0.0125, PUT, CALL);

    store.replace(spy);

    assertThat(store.findAll()).containsExactly(spy);
  }

  @Test
  void replace_removes_contracts_no_longer_present() {
    store.replace(snapshot("SPY", 681.5, 0.0125, PUT, CALL));
    MarketSnapshot onlyCall = snapshot("SPY", 682.0, 0.0125, CALL);

    store.replace(onlyCall);

    assertThat(store.findAll()).containsExactly(onlyCall);
    assertThat(database.countRows("option_snapshot_contract")).isEqualTo(1);
  }

  @Test
  void replace_does_not_touch_other_snapshots() {
    MarketSnapshot xlf = snapshot("XLF", 52.1, 0.015, CALL);
    store.replace(snapshot("SPY", 681.5, 0.0125, PUT, CALL));
    store.replace(xlf);

    MarketSnapshot newSpy = snapshot("SPY", 690.0, 0.0125, PUT);
    store.replace(newSpy);

    assertThat(store.findAll()).containsExactly(newSpy, xlf);
  }

  @Test
  void reads_in_symbol_then_date_order() {
    MarketSnapshot xlf = snapshot("XLF", 52.1, null);
    MarketSnapshot spyLater =
        new MarketSnapshot("SPY", DAY.plusDays(1), 683.0, 0.01, List.of(CALL));
    MarketSnapshot spy = snapshot("SPY", 681.5, 0.0125, PUT);

    store.replace(xlf);
    store.replace(spyLater);
    store.replace(spy);

    assertThat(store.findAll()).containsExactly(spy, spyLater, xlf);
  }

  @Test
  void reads_contracts_in_canonical_order() {
    MarketSnapshot spy = snapshot("SPY", 681.5, 0.0125, CALL, PUT);

    store.replace(spy);

    assertThat(store.findAll().get(0).contracts()).containsExactly(PUT, CALL);
  }

  @Test
  void snapshot_without_contracts_round_trips() {
    MarketSnapshot empty = snapshot("SPY", 681.5, 0.0125);

    store.replace(empty);

    assertThat(store.findAll()).containsExactly(empty);
  }

  @Test
  void missing_dividend_round_trips_as_null() {
    store.replace(snapshot("SPY", 681.5, null, PUT));
    store.replace(snapshot("XLF", 52.1, 0.0, CALL));

    List<MarketSnapshot> all = store.findAll();

    assertThat(all.get(0).dividendYield()).isNull();
    assertThat(all.get(1).dividendYield()).isEqualTo(0.0);
  }

  @Test
  void survives_a_restart() {
    MarketSnapshot spy = snapshot("SPY", 681.5, 0.0125, PUT, CALL);
    store.replace(spy);

    TestDatabase reopened = TestDatabase.open(directory);
    SqliteMarketSnapshotStore restarted =
        new SqliteMarketSnapshotStore(reopened.jdbc(), reopened.transactions());

    assertThat(restarted.findAll()).containsExactly(spy);
  }

  @Test
  void unknown_option_type_in_the_database_fails_clearly() {
    store.replace(snapshot("SPY", 681.5, 0.0125));
    database
        .jdbc()
        .sql(
            "INSERT INTO option_snapshot_contract (symbol, date, type, strike, expiry, bid, ask)"
                + " VALUES ('SPY', '2026-12-16', 'X', 690, '2026-12-18', 1, 2)")
        .update();

    assertThatThrownBy(() -> store.findAll())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("X");
  }

  @Test
  void replace_is_atomic() {
    MarketSnapshot original = snapshot("SPY", 681.5, 0.0125, PUT);
    store.replace(original);
    database
        .jdbc()
        .sql(
            "CREATE TRIGGER fail_contract BEFORE INSERT ON option_snapshot_contract"
                + " WHEN NEW.strike = 700 BEGIN SELECT RAISE(ABORT, 'forced'); END")
        .update();
    MarketOptionQuote poison =
        new MarketOptionQuote(OptionType.CALL, 700, LocalDate.of(2027, 3, 19), 1, 2);

    assertThatThrownBy(() -> store.replace(snapshot("SPY", 700.0, null, CALL, poison)))
        .isInstanceOf(DataAccessException.class);

    assertThat(store.findAll()).containsExactly(original);
  }
}
