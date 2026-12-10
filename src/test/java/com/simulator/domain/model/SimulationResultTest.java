package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimulationResultTest {

  private static final Candle CANDLE =
      new Candle(LocalDate.of(2026, 1, 5), 100.0, 105.0, 95.0, 102.0, 1_000L);
  private static final SimulationConfig CONFIG =
      new SimulationConfig(
          "ACME", LocalDate.of(2026, 1, 2), 1, 1, 0L, 100.0, TestSimulations.gbm(0.0, 0.2));
  private static final SimulatedPath PATH = new SimulatedPath(0, List.of(CANDLE));
  private static final AssetOrigin IMPORTED = new AssetOrigin.Imported("AAPL", "Apple Inc.", "USD");

  @Test
  void keeps_id_config_and_paths() {
    SimulationResult result = new SimulationResult(TestSimulations.ID, CONFIG, List.of(PATH));

    assertThat(result.id()).isEqualTo(TestSimulations.ID);
    assertThat(result.config()).isEqualTo(CONFIG);
    assertThat(result.paths()).containsExactly(PATH);
  }

  @Test
  void rejects_null_id() {
    assertThatThrownBy(() -> new SimulationResult(null, CONFIG, List.of(PATH)))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("id");
  }

  @Test
  void rejects_null_config() {
    assertThatThrownBy(() -> new SimulationResult(TestSimulations.ID, null, List.of(PATH)))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("config");
  }

  @Test
  void rejects_null_paths() {
    assertThatThrownBy(() -> new SimulationResult(TestSimulations.ID, CONFIG, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("paths");
  }

  @Test
  void three_argument_constructor_means_simulated() {
    SimulationResult result = new SimulationResult(TestSimulations.ID, CONFIG, List.of(PATH));

    assertThat(result.origin()).isEqualTo(AssetOrigin.SIMULATED);
  }

  @Test
  void keeps_an_imported_origin() {
    SimulationResult result =
        new SimulationResult(TestSimulations.ID, CONFIG, List.of(PATH), IMPORTED);

    assertThat(result.origin()).isEqualTo(IMPORTED);
    assertThat(result.paths()).containsExactly(PATH);
  }

  @Test
  void rejects_null_origin() {
    assertThatThrownBy(() -> new SimulationResult(TestSimulations.ID, CONFIG, List.of(PATH), null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("origin");
  }

  @Test
  void results_with_different_origin_are_not_equal() {
    SimulationResult simulated = new SimulationResult(TestSimulations.ID, CONFIG, List.of(PATH));
    SimulationResult imported =
        new SimulationResult(TestSimulations.ID, CONFIG, List.of(PATH), IMPORTED);

    assertThat(imported).isNotEqualTo(simulated);
  }

  @Test
  void rejects_path_count_mismatch() {
    assertThatThrownBy(() -> new SimulationResult(TestSimulations.ID, CONFIG, List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("paths");
  }
}
