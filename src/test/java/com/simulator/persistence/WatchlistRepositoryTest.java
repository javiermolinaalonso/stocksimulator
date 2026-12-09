package com.simulator.persistence;

import static com.simulator.support.TestMarketData.AAPL_CANDLES;
import static com.simulator.support.TestMarketData.id;
import static com.simulator.support.TestMarketData.imported;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.persistence.sqlite.SqliteRealTickerStore;
import com.simulator.support.TestDatabase;
import com.simulator.support.TestSimulations;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;

class WatchlistRepositoryTest {

  @TempDir Path directory;

  // Cada repositorio nuevo sobre el mismo fichero equivale a un reinicio de la aplicación.
  private WatchlistRepository restart() {
    return new WatchlistRepository(
        new InMemorySimulationRepository(), TestDatabase.open(directory).store());
  }

  private static SimulationResult simulated() {
    return TestSimulations.engine().simulate(id(9), TestSimulations.config(1, 5));
  }

  @Test
  void loads_stored_real_tickers_when_created() {
    SimulationResult first = imported(id(1), "AAA");
    SimulationResult second = imported(id(2), "BBB");
    SqliteRealTickerStore store = TestDatabase.open(directory).store();
    store.save(first);
    store.save(second);

    WatchlistRepository repository = restart();

    assertThat(repository.findAll()).containsExactly(first, second);
    assertThat(repository.findById(id(1))).contains(first);
    assertThat(repository.findById(id(2))).contains(second);
  }

  @Test
  void persists_imported_assets() {
    SimulationResult apple = imported(id(1), "AAPL");
    WatchlistRepository repository = restart();

    repository.save(apple);

    assertThat(repository.findAll()).containsExactly(apple);
    assertThat(restart().findAll()).containsExactly(apple);
  }

  @Test
  void keeps_simulated_assets_only_in_memory() {
    SimulationResult acme = simulated();
    WatchlistRepository repository = restart();

    repository.save(acme);

    assertThat(repository.findAll()).containsExactly(acme);
    assertThat(repository.findById(acme.id())).contains(acme);
    assertThat(restart().findAll()).isEmpty();
  }

  @Test
  void replacing_an_imported_asset_keeps_its_place() {
    SimulationResult original = imported(id(1), "AAA");
    SimulationResult acme = simulated();
    SimulationResult replacement = imported(id(1), "AAA", AAPL_CANDLES.subList(0, 2));
    WatchlistRepository repository = restart();

    repository.save(original);
    repository.save(acme);
    repository.save(replacement);

    assertThat(repository.findAll()).containsExactly(replacement, acme);
    List<SimulationResult> afterRestart = restart().findAll();
    assertThat(afterRestart).containsExactly(replacement);
    assertThat(afterRestart.getFirst().paths().getFirst().candles())
        .containsExactlyElementsOf(AAPL_CANDLES.subList(0, 2));
  }

  @Test
  void writes_to_the_database_before_memory() {
    SimulationResult original = imported(id(1), "AAA");
    Candle first = AAPL_CANDLES.getFirst();
    SimulationResult broken = imported(id(2), "BBB", List.of(first, first));
    WatchlistRepository repository = restart();
    repository.save(original);

    assertThatThrownBy(() -> repository.save(broken)).isInstanceOf(DataAccessException.class);

    assertThat(repository.findAll()).containsExactly(original);
    assertThat(repository.findById(id(2))).isEmpty();
  }
}
