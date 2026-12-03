package com.simulator.domain.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StrategySignalsTest {

  @Test
  void rejects_indicator_with_different_length_than_signals() {
    List<Signal> signals = List.of(Signal.NONE, Signal.BUY, Signal.SELL);
    IndicatorLine shorter = new IndicatorLine("SMA 3", List.of(1.0, 2.0));

    assertThatThrownBy(() -> new StrategySignals(signals, List.of(shorter)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void accepts_indicators_with_same_length_as_signals() {
    List<Signal> signals = new ArrayList<>(List.of(Signal.NONE, Signal.BUY, Signal.SELL));
    IndicatorLine sma = new IndicatorLine("SMA 3", Arrays.asList(null, null, 2.0));
    List<IndicatorLine> indicators = new ArrayList<>(List.of(sma));

    StrategySignals result = new StrategySignals(signals, indicators);
    signals.clear();
    indicators.clear();

    assertThat(result.signals()).containsExactly(Signal.NONE, Signal.BUY, Signal.SELL);
    assertThat(result.indicators()).containsExactly(sma);
    assertThatThrownBy(() -> result.signals().add(Signal.BUY))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> result.indicators().add(sma))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void indicator_line_keeps_null_for_undefined_values() {
    List<Double> values = new ArrayList<>(Arrays.asList(null, null, 2.0));

    IndicatorLine line = new IndicatorLine("SMA 3", values);
    values.set(2, 99.0);

    assertThat(line.values()).containsExactly(null, null, 2.0);
    assertThatThrownBy(() -> line.values().set(0, 1.0))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " "})
  void rejects_blank_indicator_label(String label) {
    assertThatThrownBy(() -> new IndicatorLine(label, List.of(1.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
