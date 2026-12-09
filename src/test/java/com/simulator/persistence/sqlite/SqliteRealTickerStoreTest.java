package com.simulator.persistence.sqlite;

import static com.simulator.support.TestMarketData.AAPL_CANDLES;
import static com.simulator.support.TestMarketData.id;
import static com.simulator.support.TestMarketData.imported;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.market.ImportedSeries;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.support.TestDatabase;
import com.simulator.support.TestSimulations;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;

class SqliteRealTickerStoreTest {

  @TempDir Path directory;

  private TestDatabase database;
  private SqliteRealTickerStore store;

  @BeforeEach
  void openDatabase() {
    database = TestDatabase.open(directory);
    store = database.store();
  }

  private long storedCandles(UUID tickerId) {
    return database
        .jdbc()
        .sql("SELECT COUNT(*) FROM real_ticker_candle WHERE ticker_id = ?")
        .param(tickerId.toString())
        .query(Long.class)
        .single();
  }

  private static SimulationResult withRepeatedDate(UUID id, String symbol) {
    Candle first = AAPL_CANDLES.getFirst();
    return imported(id, symbol, List.of(first, first));
  }

  @Test
  void starts_empty() {
    assertThat(store.findAll()).isEmpty();
  }

  @Test
  void round_trips_an_imported_asset_exactly() {
    SimulationResult apple = imported(id(1), "AAPL");

    store.save(apple);

    assertThat(store.findAll()).containsExactly(apple);
  }

  // Los REAL de SQLite son double de 8 bytes: un backtest repetido tras un reinicio solo es
  // idéntico si ningún precio pasa por texto ni por decimal.
  @Test
  void stores_prices_bit_for_bit() {
    Candle awkward =
        new Candle(
            LocalDate.of(2025, 1, 2),
            Math.nextUp(100.0),
            0.1 + 0.2 + 200,
            99.0,
            100.0 + 1.0 / 3.0,
            Long.MAX_VALUE);

    store.save(imported(id(1), "BITS", List.of(awkward)));

    Candle read = store.findAll().getFirst().paths().getFirst().candles().getFirst();
    assertThat(Double.doubleToRawLongBits(read.open()))
        .isEqualTo(Double.doubleToRawLongBits(awkward.open()));
    assertThat(Double.doubleToRawLongBits(read.high()))
        .isEqualTo(Double.doubleToRawLongBits(awkward.high()));
    assertThat(Double.doubleToRawLongBits(read.low()))
        .isEqualTo(Double.doubleToRawLongBits(awkward.low()));
    assertThat(Double.doubleToRawLongBits(read.close()))
        .isEqualTo(Double.doubleToRawLongBits(awkward.close()));
    assertThat(read.volume()).isEqualTo(Long.MAX_VALUE);
  }

  @Test
  void keeps_a_null_currency_and_a_suffixed_ticker() {
    SimulationResult suffixed =
        ImportedSeries.toResult(
            id(1), "AAPL-001", new AssetOrigin.Imported("AAPL", "AAPL", null), AAPL_CANDLES);

    store.save(suffixed);

    SimulationResult read = store.findAll().getFirst();
    assertThat(read).isEqualTo(suffixed);
    assertThat(read.config().ticker()).isEqualTo("AAPL-001");
    assertThat(read.origin()).isEqualTo(new AssetOrigin.Imported("AAPL", "AAPL", null));
  }

  // Ids y símbolos en orden distinto al de alta: el orden sale de la posición, no de la clave.
  @Test
  void lists_in_order_of_first_import() {
    SimulationResult first = imported(id(3), "CCC");
    SimulationResult second = imported(id(1), "AAA");
    SimulationResult third = imported(id(2), "BBB");

    store.save(first);
    store.save(second);
    store.save(third);

    assertThat(store.findAll()).containsExactly(first, second, third);
  }

  @Test
  void replacing_keeps_the_position_and_drops_previous_candles() {
    SimulationResult original = imported(id(1), "AAA");
    SimulationResult other = imported(id(2), "BBB");
    SimulationResult replacement =
        ImportedSeries.toResult(
            id(1),
            "AAA-001",
            new AssetOrigin.Imported("AAA", "Renamed", "EUR"),
            AAPL_CANDLES.subList(0, 2));

    store.save(original);
    store.save(other);
    store.save(replacement);

    assertThat(store.findAll()).containsExactly(replacement, other);
    assertThat(storedCandles(id(1))).isEqualTo(2);
    assertThat(database.countRows("real_ticker")).isEqualTo(2);
  }

  @Test
  void a_failed_replacement_leaves_the_previous_copy() {
    SimulationResult original = imported(id(1), "AAA");
    store.save(original);

    assertThatThrownBy(() -> store.save(withRepeatedDate(id(1), "AAA")))
        .isInstanceOf(DataAccessException.class)
        .hasStackTraceContaining("real_ticker_candle");

    assertThat(store.findAll()).containsExactly(original);
    assertThat(storedCandles(id(1))).isEqualTo(AAPL_CANDLES.size());
  }

  @Test
  void a_failed_first_import_writes_nothing() {
    assertThatThrownBy(() -> store.save(withRepeatedDate(id(1), "AAA")))
        .isInstanceOf(DataAccessException.class);

    assertThat(database.countRows("real_ticker")).isZero();
    assertThat(database.countRows("real_ticker_candle")).isZero();
  }

  @Test
  void rejects_simulated_assets() {
    SimulationResult simulated =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(1, 5));

    assertThatThrownBy(() -> store.save(simulated)).isInstanceOf(IllegalArgumentException.class);

    assertThat(database.countRows("real_ticker")).isZero();
    assertThat(database.countRows("real_ticker_candle")).isZero();
  }

  @Test
  void reads_the_same_assets_after_reopening_the_file() {
    SimulationResult first = imported(id(1), "AAA");
    SimulationResult second = imported(id(2), "BBB");
    store.save(first);
    store.save(second);

    assertThat(TestDatabase.open(directory).store().findAll()).containsExactly(first, second);
  }
}
