package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.statistics.facts.StylizedFacts;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StatisticsServiceTest {

  private static final int PATHS = 3;
  private static final int DAYS = 60;
  private static final UUID UNKNOWN = UUID.fromString("00000000-0000-0000-0000-000000000099");
  private static final UUID IMPORTED_ID = TestMarketData.id(50);

  // Ids secuenciales: la simulación principal recibe …01 (TestSimulations.ID) y las que se crean
  // en un test, los siguientes.
  private final SimulationService simulations =
      new SimulationService(
          TestSimulations.engine(),
          new InMemorySimulationRepository(),
          TestMarketData.sequentialIds(),
          new SimulationProperties(100, 5040));
  private final SimulationResult simulation =
      simulations.simulate(TestSimulations.config(PATHS, DAYS));
  private final StatisticsService service = new StatisticsService(simulations);

  private static List<List<Candle>> candlesOf(SimulationResult result) {
    return result.paths().stream().map(SimulatedPath::candles).toList();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2})
  void report_of_one_path(int pathIndex) {
    StatisticsReport report = service.report(simulation.id(), pathIndex);

    assertThat(report.simulation()).isEqualTo(simulation);
    assertThat(report.pathIndex()).isEqualTo(pathIndex);
    assertThat(report.facts())
        .isEqualTo(StylizedFacts.of(List.of(simulation.paths().get(pathIndex).candles())));
  }

  @Test
  void mean_report_of_all_paths() {
    StatisticsReport report = service.meanReport(simulation.id());

    assertThat(report.simulation()).isEqualTo(simulation);
    assertThat(report.pathIndex()).isNull();
    assertThat(report.facts()).isEqualTo(StylizedFacts.of(candlesOf(simulation)));
  }

  @Test
  void mean_report_of_a_single_path_asset_equals_its_path_report() {
    SimulationResult single = simulations.simulate(TestSimulations.config(1, DAYS));

    assertThat(service.meanReport(single.id()).facts())
        .isEqualTo(service.report(single.id(), 0).facts());
  }

  @Test
  void report_of_an_imported_ticker() {
    SimulationResult imported =
        simulations.storeImported(TestMarketData.imported(IMPORTED_ID, "AAPL"));

    StatisticsReport report = service.report(imported.id(), 0);

    assertThat(report.simulation()).isEqualTo(imported);
    assertThat(report.simulation().origin()).isInstanceOf(AssetOrigin.Imported.class);
    assertThat(report.pathIndex()).isZero();
    assertThat(report.facts()).isEqualTo(StylizedFacts.of(List.of(TestMarketData.AAPL_CANDLES)));
  }

  @Test
  void unknown_simulation_throws_not_found() {
    assertThatThrownBy(() -> service.report(UNKNOWN, 0))
        .isInstanceOf(SimulationNotFoundException.class)
        .hasMessage("simulation not found: " + UNKNOWN);
    assertThatThrownBy(() -> service.meanReport(UNKNOWN))
        .isInstanceOf(SimulationNotFoundException.class)
        .hasMessage("simulation not found: " + UNKNOWN);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, PATHS})
  void unknown_path_throws_scenario_not_found(int pathIndex) {
    assertThatThrownBy(() -> service.report(simulation.id(), pathIndex))
        .isInstanceOf(ScenarioNotFoundException.class);
  }

  @Test
  void same_request_gives_identical_report() {
    assertThat(service.report(simulation.id(), 1)).isEqualTo(service.report(simulation.id(), 1));
    assertThat(service.meanReport(simulation.id())).isEqualTo(service.meanReport(simulation.id()));
  }
}
