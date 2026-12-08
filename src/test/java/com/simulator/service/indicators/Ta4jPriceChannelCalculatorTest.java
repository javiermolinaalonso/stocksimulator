package com.simulator.service.indicators;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.indicator.ChannelBound;
import com.simulator.domain.indicator.PriceChannelCalculator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.donchian.DonchianBreakoutStrategy;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

// Comparación exacta: máximo y mínimo no hacen aritmética y DoubleNum conserva el double.
class Ta4jPriceChannelCalculatorTest {

  // Filas {open, high, low, close}. Los cierres difieren de high/low para que un canal sobre
  // cierres dé otros valores (p. ej. 14 y no 15 en i = 2 con ventana 2).
  private static final double[][] ROWS = {
    {10, 12, 9, 11},
    {11, 15, 10, 14},
    {14, 14, 8, 9},
    {9, 13, 9, 12},
    {12, 16, 11, 15},
  };

  private final PriceChannelCalculator calculator = new Ta4jPriceChannelCalculator();

  static Stream<Arguments> upperByWindow() {
    return Stream.of(
        Arguments.of(2, series(null, null, 15.0, 15.0, 14.0)),
        Arguments.of(3, series(null, null, null, 15.0, 15.0)));
  }

  static Stream<Arguments> lowerByWindow() {
    return Stream.of(
        Arguments.of(2, series(null, null, 9.0, 8.0, 8.0)),
        Arguments.of(3, series(null, null, null, 8.0, 8.0)));
  }

  static Stream<Arguments> boundsAndWindowsNotLowerThanSize() {
    return Stream.of(ChannelBound.values())
        .flatMap(bound -> Stream.of(Arguments.of(bound, 5), Arguments.of(bound, 6)));
  }

  @ParameterizedTest
  @MethodSource("upperByWindow")
  void upper_is_highest_high_of_previous_sessions(int window, List<Double> expected) {
    assertThat(calculator.channel(candles(), ChannelBound.UPPER, window)).isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("lowerByWindow")
  void lower_is_lowest_low_of_previous_sessions(int window, List<Double> expected) {
    assertThat(calculator.channel(candles(), ChannelBound.LOWER, window)).isEqualTo(expected);
  }

  // Con ventana 1 cada valor es el high/low de la vela anterior: el high 16 de la última vela
  // no aparece nunca.
  @Test
  void excludes_the_current_candle() {
    assertThat(calculator.channel(candles(), ChannelBound.UPPER, 1))
        .isEqualTo(series(null, 12.0, 15.0, 14.0, 13.0))
        .doesNotContain(16.0);
    assertThat(calculator.channel(candles(), ChannelBound.LOWER, 1))
        .isEqualTo(series(null, 9.0, 10.0, 8.0, 9.0));
  }

  @ParameterizedTest
  @MethodSource("boundsAndWindowsNotLowerThanSize")
  void window_not_lower_than_size_gives_only_nulls(ChannelBound bound, int window) {
    assertThat(calculator.channel(candles(), bound, window))
        .hasSize(ROWS.length)
        .containsOnlyNulls();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejects_non_positive_window(int window) {
    for (ChannelBound bound : ChannelBound.values()) {
      assertThatThrownBy(() -> calculator.channel(candles(), bound, window))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @ParameterizedTest
  @EnumSource(ChannelBound.class)
  void returns_one_value_per_candle_in_an_unmodifiable_list(ChannelBound bound) {
    List<Double> values = calculator.channel(candles(), bound, 2);

    assertThat(values).hasSize(ROWS.length);
    assertThatThrownBy(() -> values.add(1.0)).isInstanceOf(UnsupportedOperationException.class);
  }

  @ParameterizedTest
  @EnumSource(ChannelBound.class)
  void empty_candles_give_empty_list(ChannelBound bound) {
    assertThat(calculator.channel(List.of(), bound, 2)).isEmpty();
  }

  @ParameterizedTest
  @EnumSource(ChannelBound.class)
  void same_inputs_give_identical_values(ChannelBound bound) {
    List<Double> first = calculator.channel(candles(), bound, 2);
    List<Double> second = calculator.channel(candles(), bound, 2);
    List<Double> fresh = new Ta4jPriceChannelCalculator().channel(candles(), bound, 2);

    assertThat(second).isEqualTo(first);
    assertThat(fresh).isEqualTo(first);
  }

  // Ejemplo trabajado de #50 (entrada 3, salida 2, apertura = cierre), ahora con TA4j real.
  @Test
  void drives_donchian_breakout_with_the_real_channel() {
    DonchianBreakoutStrategy strategy =
        new DonchianBreakoutStrategy(new Ta4jPriceChannelCalculator());
    StrategyParameters parameters =
        StrategyParameters.resolve(
            strategy.descriptor(), Map.of("entryWindow", "3", "exitWindow", "2"));

    StrategySignals result =
        strategy.evaluate(candlesClosingAt(10, 11, 12, 11, 13, 12, 10, 9, 11, 14), parameters);

    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("....B.S..B"));
    assertThat(result.indicators())
        .containsExactly(
            new IndicatorLine(
                "Máximo 3", series(null, null, null, 12.0, 12.0, 13.0, 13.0, 13.0, 12.0, 11.0)),
            new IndicatorLine(
                "Mínimo 2", series(null, null, 10.0, 11.0, 11.0, 11.0, 12.0, 10.0, 9.0, 9.0)));
  }

  private static List<Candle> candles() {
    return TestCandles.ohlc(ROWS);
  }

  private static List<Candle> candlesClosingAt(double... closes) {
    double[][] openClose = new double[closes.length][];
    for (int i = 0; i < closes.length; i++) {
      openClose[i] = new double[] {closes[i], closes[i]};
    }
    return TestCandles.of(openClose);
  }

  private static List<Double> series(Double... values) {
    return Arrays.asList(values);
  }
}
