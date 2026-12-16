package com.simulator.persistence.sqlite;

import static com.simulator.support.TestMarketData.id;
import static com.simulator.support.TestMarketData.imported;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.support.TestDatabase;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

class MarketCalibrationMigrationTest {

  private static final UUID APPLE = id(1);
  private static final String DATE = "2026-12-15";
  private static final double RATE = 0.04354889381879182;

  @TempDir Path directory;

  private static List<Map<String, Object>> rows(TestDatabase database, String sql) {
    return database.jdbc().sql(sql).query().listOfRows();
  }

  private static void insertRate(JdbcClient jdbc, String series) {
    jdbc.sql("INSERT INTO rate_curve_point (date, series, tenor_years, rate) VALUES (?, ?, ?, ?)")
        .params(DATE, series, 0.25, RATE)
        .update();
  }

  private static void insertSnapshot(JdbcClient jdbc, String symbol, Double dividendYield) {
    jdbc.sql("INSERT INTO option_snapshot (symbol, date, spot, dividend_yield) VALUES (?, ?, ?, ?)")
        .params(symbol, DATE, 250.5, dividendYield)
        .update();
  }

  private static void insertContract(JdbcClient jdbc, String expiry) {
    jdbc.sql(
            "INSERT INTO option_snapshot_contract (symbol, date, type, strike, expiry, bid, ask)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?)")
        .params("AAPL", DATE, "CALL", 250.0, expiry, 1.5, 1.6)
        .update();
  }

  @Test
  void v3_keeps_existing_data() {
    TestDatabase old = TestDatabase.openUpTo(directory, "2");
    old.store().save(imported(APPLE, "AAPL"));
    old.eventStore()
        .replace(
            APPLE,
            List.of(
                new ScheduledEvent(
                    id(101), LocalDate.of(2025, 1, 6), ScheduledEventType.EARNINGS, 0.05)));
    String candles = "SELECT * FROM real_ticker_candle ORDER BY date";
    List<Map<String, Object>> tickersBefore = rows(old, "SELECT * FROM real_ticker");
    List<Map<String, Object>> candlesBefore = rows(old, candles);
    List<Map<String, Object>> eventsBefore = rows(old, "SELECT * FROM scheduled_event");
    assertThat(tickersBefore).hasSize(1);
    assertThat(candlesBefore).hasSizeGreaterThanOrEqualTo(2);
    assertThat(eventsBefore).hasSize(1);

    TestDatabase migrated = TestDatabase.open(directory);

    assertThat(rows(migrated, "SELECT * FROM real_ticker")).isEqualTo(tickersBefore);
    assertThat(rows(migrated, candles)).isEqualTo(candlesBefore);
    assertThat(rows(migrated, "SELECT * FROM scheduled_event")).isEqualTo(eventsBefore);
  }

  @Test
  void v3_creates_empty_tables() {
    TestDatabase database = TestDatabase.open(directory);

    assertThat(database.countRows("rate_curve_point")).isZero();
    assertThat(database.countRows("option_snapshot")).isZero();
    assertThat(database.countRows("option_snapshot_contract")).isZero();
  }

  @Test
  void rate_point_key_is_date_and_series() {
    TestDatabase database = TestDatabase.open(directory);
    JdbcClient jdbc = database.jdbc();
    insertRate(jdbc, "IRX");

    assertThatThrownBy(() -> insertRate(jdbc, "IRX")).isInstanceOf(DataAccessException.class);
    insertRate(jdbc, "FVX");

    assertThat(database.countRows("rate_curve_point")).isEqualTo(2);
  }

  @Test
  void contract_key_is_symbol_date_type_strike_expiry() {
    TestDatabase database = TestDatabase.open(directory);
    JdbcClient jdbc = database.jdbc();
    insertSnapshot(jdbc, "AAPL", 0.0125);
    insertContract(jdbc, "2027-01-15");

    assertThatThrownBy(() -> insertContract(jdbc, "2027-01-15"))
        .isInstanceOf(DataAccessException.class);
    insertContract(jdbc, "2027-02-19");

    assertThat(database.countRows("option_snapshot_contract")).isEqualTo(2);
  }

  @Test
  void reals_round_trip_bit_for_bit() {
    JdbcClient jdbc = TestDatabase.open(directory).jdbc();
    insertRate(jdbc, "IRX");

    double stored =
        jdbc.sql("SELECT rate FROM rate_curve_point WHERE series = 'IRX'")
            .query(Double.class)
            .single();

    assertThat(Double.doubleToRawLongBits(stored)).isEqualTo(Double.doubleToRawLongBits(RATE));
  }

  @Test
  void dividend_yield_is_nullable() {
    JdbcClient jdbc = TestDatabase.open(directory).jdbc();
    insertSnapshot(jdbc, "AAPL", null);
    insertSnapshot(jdbc, "MSFT", 0.0125);

    List<Object> missing =
        jdbc.sql("SELECT dividend_yield FROM option_snapshot WHERE symbol = 'AAPL'")
            .query((rs, n) -> rs.getObject(1))
            .list();
    Double present =
        jdbc.sql("SELECT dividend_yield FROM option_snapshot WHERE symbol = 'MSFT'")
            .query(Double.class)
            .single();

    assertThat(missing).containsExactly((Object) null);
    assertThat(present).isEqualTo(0.0125);
  }
}
