package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimulatedPathTest {

  private static final Candle CANDLE =
      new Candle(LocalDate.of(2026, 1, 5), 100.0, 105.0, 95.0, 102.0, 1_000L);

  @Test
  void keeps_index_and_candles() {
    SimulatedPath path = new SimulatedPath(3, List.of(CANDLE));

    assertThat(path.index()).isEqualTo(3);
    assertThat(path.candles()).containsExactly(CANDLE);
  }

  @Test
  void copies_candles_defensively() {
    List<Candle> candles = new ArrayList<>(List.of(CANDLE));

    SimulatedPath path = new SimulatedPath(0, candles);
    candles.clear();

    assertThat(path.candles()).containsExactly(CANDLE);
  }

  @Test
  void rejects_negative_index() {
    assertThatThrownBy(() -> new SimulatedPath(-1, List.of(CANDLE)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("index");
  }

  @Test
  void rejects_null_candles() {
    assertThatThrownBy(() -> new SimulatedPath(0, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("candles");
  }

  @Test
  void rejects_empty_candles() {
    assertThatThrownBy(() -> new SimulatedPath(0, List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("candles");
  }
}
