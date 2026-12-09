package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.SimulationLimitExceededException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SimulationServiceTest {

  // TestSimulations.ID (…01) es el que recibe toda simulación generada por `service`.
  private static final UUID IMPORTED_ID = TestMarketData.id(2);
  private static final UUID REIMPORTED_ID = TestMarketData.id(3);
  private static final List<Candle> TWO_CANDLES = TestMarketData.AAPL_CANDLES.subList(0, 2);

  private final InMemorySimulationRepository repository = new InMemorySimulationRepository();
  private final SimulationService service =
      new SimulationService(
          TestSimulations.engine(),
          repository,
          () -> TestSimulations.ID,
          new SimulationProperties(2, 10));

  @Test
  void simulates_and_persists_the_result() {
    SimulationResult result = service.simulate(TestSimulations.config(2, 5));

    assertThat(result.id()).isEqualTo(TestSimulations.ID);
    assertThat(repository.findById(TestSimulations.ID)).containsSame(result);
  }

  @Test
  void rejects_too_many_paths() {
    SimulationConfig config = TestSimulations.config(3, 1);

    assertThatThrownBy(() -> service.simulate(config))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage("paths must be <= 2");
    assertThat(repository.findById(TestSimulations.ID)).isEmpty();
  }

  @Test
  void rejects_too_many_days() {
    SimulationConfig config = TestSimulations.config(1, 11);

    assertThatThrownBy(() -> service.simulate(config))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage("days must be <= 10");
    assertThat(repository.findById(TestSimulations.ID)).isEmpty();
  }

  @Test
  void suffixes_repeated_tickers() {
    UUID firstId = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    UUID secondId = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    UUID thirdId = UUID.fromString("00000000-0000-0000-0000-0000000000b3");
    Deque<UUID> ids = new ArrayDeque<>(List.of(firstId, secondId, thirdId));
    SimulationService suffixing =
        new SimulationService(
            TestSimulations.engine(), repository, ids::poll, new SimulationProperties(2, 10));

    SimulationResult first = suffixing.simulate(TestSimulations.config(1, 1));
    SimulationResult second = suffixing.simulate(TestSimulations.config(1, 1));
    SimulationResult third = suffixing.simulate(TestSimulations.config(1, 1));

    assertThat(first.config().ticker()).isEqualTo("ACME");
    assertThat(second.config().ticker()).isEqualTo("ACME-001");
    assertThat(third.config().ticker()).isEqualTo("ACME-002");
  }

  @Test
  void reuses_the_first_free_suffix() {
    UUID firstId = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    UUID secondId = UUID.fromString("00000000-0000-0000-0000-0000000000c2");
    UUID thirdId = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    Deque<UUID> ids = new ArrayDeque<>(List.of(firstId, secondId, thirdId));
    SimulationService suffixing =
        new SimulationService(
            TestSimulations.engine(), repository, ids::poll, new SimulationProperties(2, 10));

    suffixing.simulate(TestSimulations.config(1, 1));
    suffixing.simulate(TestSimulations.config(1, 1).withTicker("ACME-001"));
    SimulationResult third = suffixing.simulate(TestSimulations.config(1, 1));

    assertThat(third.config().ticker()).isEqualTo("ACME-002");
  }

  @Test
  void keeps_a_different_ticker_untouched() {
    SimulationResult result = service.simulate(TestSimulations.config(1, 1).withTicker("OTHER"));

    assertThat(result.config().ticker()).isEqualTo("OTHER");
  }

  @Test
  void finds_a_persisted_simulation() {
    SimulationResult saved = service.simulate(TestSimulations.config(1, 1));

    assertThat(service.findById(saved.id())).isSameAs(saved);
  }

  @Test
  void rejects_unknown_simulation() {
    UUID unknown = UUID.fromString("00000000-0000-0000-0000-000000000099");

    assertThatThrownBy(() -> service.findById(unknown))
        .isInstanceOf(SimulationNotFoundException.class)
        .hasMessage("simulation not found: " + unknown);
  }

  @Test
  void lists_the_newest_simulation_first() {
    UUID firstId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    UUID secondId = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    Deque<UUID> ids = new ArrayDeque<>(List.of(firstId, secondId));
    SimulationService listing =
        new SimulationService(
            TestSimulations.engine(), repository, ids::poll, new SimulationProperties(2, 10));

    SimulationResult first = listing.simulate(TestSimulations.config(1, 1));
    SimulationResult second = listing.simulate(TestSimulations.config(1, 1));

    assertThat(listing.findAll()).containsExactly(second, first);
  }

  @Test
  void stores_an_imported_result_under_its_symbol() {
    SimulationResult imported = TestMarketData.imported(IMPORTED_ID, "AAPL");

    SimulationResult stored = service.storeImported(imported);

    assertThat(stored).isEqualTo(imported);
    assertThat(repository.findById(IMPORTED_ID)).contains(imported);
  }

  @Test
  void replaces_the_imported_copy_with_the_same_symbol_keeping_its_id_and_position() {
    service.storeImported(TestMarketData.imported(IMPORTED_ID, "AAPL"));
    SimulationResult generated = service.simulate(TestSimulations.config(1, 1));

    SimulationResult reimported =
        service.storeImported(TestMarketData.imported(REIMPORTED_ID, "AAPL", TWO_CANDLES));

    assertThat(reimported).isEqualTo(TestMarketData.imported(IMPORTED_ID, "AAPL", TWO_CANDLES));
    assertThat(repository.findAll()).containsExactly(reimported, generated);
    assertThat(repository.findById(REIMPORTED_ID)).isEmpty();
  }

  @Test
  void suffixes_an_imported_ticker_taken_by_a_generated_one() {
    service.simulate(TestSimulations.config(1, 1).withTicker("AAPL"));

    SimulationResult stored = service.storeImported(TestMarketData.imported(IMPORTED_ID, "AAPL"));

    assertThat(stored.id()).isEqualTo(IMPORTED_ID);
    assertThat(stored.config().ticker()).isEqualTo("AAPL-001");
    assertThat(stored.origin()).isEqualTo(TestMarketData.imported(IMPORTED_ID, "AAPL").origin());
    assertThat(stored.paths()).isEqualTo(TestMarketData.imported(IMPORTED_ID, "AAPL").paths());
  }

  @Test
  void reimport_does_not_count_its_own_previous_copy_as_taken() {
    service.simulate(TestSimulations.config(1, 1).withTicker("AAPL"));
    service.storeImported(TestMarketData.imported(IMPORTED_ID, "AAPL"));

    SimulationResult reimported =
        service.storeImported(TestMarketData.imported(REIMPORTED_ID, "AAPL", TWO_CANDLES));

    assertThat(reimported.id()).isEqualTo(IMPORTED_ID);
    assertThat(reimported.config().ticker()).isEqualTo("AAPL-001");
    assertThat(reimported.config().days()).isEqualTo(2);
    assertThat(repository.findAll()).hasSize(2);
  }

  @Test
  void never_replaces_a_generated_asset_with_the_same_name() {
    SimulationResult generated = service.simulate(TestSimulations.config(1, 1).withTicker("AAPL"));

    service.storeImported(TestMarketData.imported(IMPORTED_ID, "AAPL"));
    service.storeImported(TestMarketData.imported(REIMPORTED_ID, "AAPL", TWO_CANDLES));

    assertThat(repository.findById(TestSimulations.ID)).containsSame(generated);
    assertThat(repository.findAll()).hasSize(2);
  }

  @Test
  void generated_ticker_taken_by_a_real_one_is_suffixed() {
    service.storeImported(TestMarketData.imported(IMPORTED_ID, "AAPL"));

    SimulationResult generated = service.simulate(TestSimulations.config(1, 1).withTicker("AAPL"));

    assertThat(generated.config().ticker()).isEqualTo("AAPL-001");
    assertThat(repository.findById(IMPORTED_ID).orElseThrow().config().ticker()).isEqualTo("AAPL");
  }

  @Test
  void rejects_results_that_are_not_imported() {
    SimulationResult generated =
        TestSimulations.engine().simulate(IMPORTED_ID, TestSimulations.config(1, 1));

    assertThatThrownBy(() -> service.storeImported(generated))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(repository.findAll()).isEmpty();
  }
}
