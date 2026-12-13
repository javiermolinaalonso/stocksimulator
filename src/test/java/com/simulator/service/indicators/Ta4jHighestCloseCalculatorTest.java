package com.simulator.service.indicators;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.indicator.HighestCloseCalculator;
import com.simulator.support.TestCandles;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

// Comparación exacta: el máximo no hace aritmética y DoubleNum conserva el double.
class Ta4jHighestCloseCalculatorTest {

  private static final double[] CLOSES = {11, 14, 9, 12, 15, 10};

  private final HighestCloseCalculator calculator = new Ta4jHighestCloseCalculator();

  static Stream<Arguments> expectedByWindow() {
    return Stream.of(
        Arguments.of(1, List.of(11.0, 14.0, 9.0, 12.0, 15.0, 10.0)),
        Arguments.of(2, List.of(11.0, 14.0, 14.0, 12.0, 15.0, 15.0)),
        Arguments.of(3, List.of(11.0, 14.0, 14.0, 14.0, 15.0, 15.0)),
        Arguments.of(4, List.of(11.0, 14.0, 14.0, 14.0, 15.0, 15.0)),
        Arguments.of(6, List.of(11.0, 14.0, 14.0, 14.0, 15.0, 15.0)));
  }

  @ParameterizedTest
  @MethodSource("expectedByWindow")
  void returns_highest_close_of_the_window_including_current(int window, List<Double> expected) {
    assertThat(calculator.highestClose(TestCandles.closingAt(CLOSES), window)).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(ints = {7, 100})
  void window_larger_than_series_uses_available_sessions(int window) {
    assertThat(calculator.highestClose(TestCandles.closingAt(CLOSES), window))
        .containsExactly(11.0, 14.0, 14.0, 14.0, 15.0, 15.0)
        .doesNotContainNull();
  }

  @Test
  void increasing_series_gives_the_current_close() {
    assertThat(calculator.highestClose(TestCandles.closingAt(1, 2, 3, 4, 5), 3))
        .containsExactly(1.0, 2.0, 3.0, 4.0, 5.0);
  }

  @Test
  void decreasing_series_drops_old_maximum_when_it_leaves_the_window() {
    assertThat(calculator.highestClose(TestCandles.closingAt(5, 4, 3, 2, 1), 2))
        .containsExactly(5.0, 5.0, 4.0, 3.0, 2.0);
  }

  @Test
  void maximum_leaves_the_window_and_is_replaced_by_the_next_highest() {
    assertThat(calculator.highestClose(TestCandles.closingAt(20, 10, 12, 11, 13), 3))
        .containsExactly(20.0, 20.0, 20.0, 12.0, 13.0);
  }

  @Test
  void never_below_current_close_and_never_null() {
    List<Double> values = calculator.highestClose(TestCandles.closingAt(CLOSES), 3);

    assertThat(values).hasSize(CLOSES.length).doesNotContainNull();
    for (int i = 0; i < CLOSES.length; i++) {
      assertThat(values.get(i)).isGreaterThanOrEqualTo(CLOSES[i]);
    }
  }

  @Test
  void empty_candles_give_empty_list() {
    assertThat(calculator.highestClose(List.of(), 3)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejects_non_positive_window(int window) {
    assertThatThrownBy(() -> calculator.highestClose(TestCandles.closingAt(CLOSES), window))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void same_inputs_give_identical_values() {
    List<Double> first = calculator.highestClose(TestCandles.closingAt(CLOSES), 3);
    List<Double> second = calculator.highestClose(TestCandles.closingAt(CLOSES), 3);
    List<Double> fresh =
        new Ta4jHighestCloseCalculator().highestClose(TestCandles.closingAt(CLOSES), 3);

    assertThat(second).isEqualTo(first);
    assertThat(fresh).isEqualTo(first);
  }
}
