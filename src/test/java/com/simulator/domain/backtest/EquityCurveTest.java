package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class EquityCurveTest {

  private static final List<Double> TWO = List.of(1.0, 2.0);
  private static final List<Double> THREE = List.of(1.0, 2.0, 3.0);

  static Stream<Arguments> mismatchedSizes() {
    return Stream.of(
        Arguments.of(THREE, TWO, TWO),
        Arguments.of(TWO, THREE, TWO),
        Arguments.of(TWO, TWO, THREE));
  }

  @ParameterizedTest
  @MethodSource("mismatchedSizes")
  void rejects_series_of_different_size(
      List<Double> strategy, List<Double> dca, List<Double> contributed) {
    assertThatThrownBy(() -> new EquityCurve(strategy, dca, contributed))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void copies_the_lists_and_exposes_them_immutable() {
    List<Double> strategy = new ArrayList<>(TWO);
    EquityCurve curve = new EquityCurve(strategy, TWO, TWO);

    strategy.add(9.0);

    assertThat(curve.strategy()).containsExactly(1.0, 2.0);
    assertThatThrownBy(() -> curve.strategy().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> curve.dca().clear()).isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> curve.contributed().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
