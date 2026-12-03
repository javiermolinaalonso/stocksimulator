package com.simulator.domain.strategy.movingaverage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.indicator.MovingAverageCalculator;
import com.simulator.domain.indicator.MovingAverageType;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class MovingAverageCrossoverStrategyTest {

  private static final int SHORT = 2;
  private static final int LONG = 3;

  private final StubCalculator calculator = new StubCalculator();
  private final MovingAverageCrossoverStrategy strategy =
      new MovingAverageCrossoverStrategy(calculator);

  @Test
  void descriptor_exposes_parameters_with_defaults_and_ranges() {
    StrategyDescriptor descriptor = strategy.descriptor();

    assertThat(descriptor.id()).isEqualTo("ma-crossover");
    assertThat(descriptor.name()).isEqualTo("Cruce de medias");
    assertThat(descriptor.parameters())
        .containsExactly(
            new ChoiceParameter("maType", "Tipo de media", "SMA", List.of("SMA", "EMA")),
            new IntegerParameter("shortWindow", "Ventana corta", 7, 2, 200),
            new IntegerParameter("longWindow", "Ventana larga", 21, 3, 400));
  }

  @Test
  void moving_average_type_offers_sma_and_ema() {
    assertThat(MovingAverageType.values())
        .containsExactly(MovingAverageType.SMA, MovingAverageType.EMA);
  }

  @ParameterizedTest
  @CsvSource({"21, 21", "30, 21", "200, 3"})
  void rejects_short_window_not_lower_than_long(int shortWindow, int longWindow) {
    List<Candle> candles = TestCandles.flat(250, 100.0);
    StrategyParameters parameters = parameters("SMA", shortWindow, longWindow);

    assertThatThrownBy(() -> strategy.evaluate(candles, parameters))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("shortWindow"))
        .hasMessage("La ventana corta debe ser menor que la larga");
  }

  @ParameterizedTest
  @CsvSource({"21, 21", "21, 22", "10, 400"})
  void rejects_long_window_not_lower_than_candle_count(int candleCount, int longWindow) {
    List<Candle> candles = TestCandles.flat(candleCount, 100.0);
    StrategyParameters parameters = parameters("SMA", 7, longWindow);

    assertThatThrownBy(() -> strategy.evaluate(candles, parameters))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("longWindow"))
        .hasMessage("No hay suficientes sesiones para esta ventana");
  }

  @Test
  void accepts_long_window_just_below_candle_count() {
    List<Candle> candles = TestCandles.flat(21, 100.0);
    StrategyParameters parameters = parameters("SMA", 7, 20);

    assertThatCode(() -> strategy.evaluate(candles, parameters)).doesNotThrowAnyException();
  }

  @Test
  void detects_upward_and_downward_crosses() {
    calculator.define(SHORT, series(null, 1.0, 2.0, 3.0, 2.0, 1.0));
    calculator.define(LONG, series(null, null, 2.0, 2.0, 2.0, 2.0));

    StrategySignals result = evaluate(6, "SMA");

    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("...B.S"));
  }

  static Stream<Arguments> missingOrEqualAverages() {
    return Stream.of(
        // Igualdad en t no es cruce, ni al alza ni a la baja.
        Arguments.of(series(1.0, 2.0, 2.0, 2.0), series(2.0, 2.0, 2.0, 2.0), "...."),
        Arguments.of(series(3.0, 2.0, 2.0, 2.0), series(2.0, 2.0, 2.0, 2.0), "...."),
        // La primera vela con ambas medias no tiene t − 1 con ambas: nunca es señal.
        Arguments.of(series(null, 3.0, 1.0, 3.0), series(null, 2.0, 2.0, 2.0), "..SB"),
        Arguments.of(series(1.0, 3.0, 1.0, 1.0), series(null, 2.0, 2.0, 2.0), "..S."),
        // Un hueco en cualquiera de las dos medias anula la comparación en t y en t + 1.
        Arguments.of(series(1.0, null, 3.0, 1.0), series(2.0, 2.0, 2.0, 2.0), "...S"),
        Arguments.of(series(1.0, 3.0, 3.0, 1.0), series(2.0, null, 2.0, 2.0), "...S"),
        Arguments.of(series(1.0, 3.0, 1.0, 3.0), series(2.0, 2.0, 2.0, null), ".BS."));
  }

  @ParameterizedTest
  @MethodSource("missingOrEqualAverages")
  void ignores_days_where_either_average_is_missing_or_equal(
      List<Double> shortAverage, List<Double> longAverage, String expected) {
    calculator.define(SHORT, shortAverage);
    calculator.define(LONG, longAverage);

    StrategySignals result = evaluate(shortAverage.size(), "SMA");

    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals(expected));
  }

  @Test
  void equality_at_t_is_not_a_cross() {
    calculator.define(SHORT, series(1.0, 2.0, 2.0, 3.0, 2.0));
    calculator.define(LONG, series(2.0, 2.0, 2.0, 2.0, 2.0));

    StrategySignals result = evaluate(5, "SMA");

    // t=3: 2 ≤ 2 y 3 > 2 es cruce; t=4: 3 ≥ 2 pero 2 no es < 2.
    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("...B."));
  }

  @ParameterizedTest
  @EnumSource(MovingAverageType.class)
  void passes_type_and_windows_to_the_calculator(MovingAverageType type) {
    strategy.evaluate(TestCandles.flat(13, 100.0), parameters(type.name(), 5, 12));

    assertThat(calculator.calls())
        .containsExactlyInAnyOrder(new Call(type, 5, 13), new Call(type, 12, 13));
  }

  @Test
  void exposes_both_averages_as_indicator_lines() {
    List<Double> shortAverage =
        series(null, null, null, null, 10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 16.0, 17.0, 18.0);
    List<Double> longAverage =
        series(null, null, null, null, null, null, null, null, null, null, null, 9.0, 9.5);
    calculator.define(5, shortAverage);
    calculator.define(12, longAverage);

    StrategySignals result =
        strategy.evaluate(TestCandles.flat(13, 100.0), parameters("EMA", 5, 12));

    assertThat(result.indicators())
        .containsExactly(
            new IndicatorLine("EMA 5", shortAverage), new IndicatorLine("EMA 12", longAverage));
    assertThat(result.signals()).hasSize(13);
  }

  @Test
  void labels_default_averages_as_sma_7_and_sma_21() {
    List<Candle> candles = TestCandles.flat(30, 100.0);

    StrategySignals result = strategy.evaluate(candles, defaults());

    assertThat(result.indicators())
        .extracting(IndicatorLine::label)
        .containsExactly("SMA 7", "SMA 21");
    assertThat(result.indicators())
        .allSatisfy(line -> assertThat(line.values()).hasSize(candles.size()));
    assertThat(result.indicators().get(0).values().subList(0, 6)).containsOnlyNulls();
    assertThat(result.indicators().get(1).values().subList(0, 20)).containsOnlyNulls();
    assertThat(calculator.calls())
        .containsExactlyInAnyOrder(
            new Call(MovingAverageType.SMA, 7, 30), new Call(MovingAverageType.SMA, 21, 30));
  }

  @Test
  void same_inputs_give_identical_signals() {
    List<Candle> candles = TestCandles.flat(6, 100.0);
    calculator.define(SHORT, series(null, 1.0, 2.0, 3.0, 2.0, 1.0));
    calculator.define(LONG, series(null, null, 2.0, 2.0, 2.0, 2.0));
    StrategyParameters parameters = parameters("SMA", SHORT, LONG);

    StrategySignals first = strategy.evaluate(candles, parameters);
    StrategySignals second = strategy.evaluate(candles, parameters);
    StrategySignals fresh =
        new MovingAverageCrossoverStrategy(calculator).evaluate(candles, parameters);

    assertThat(second).isEqualTo(first);
    assertThat(fresh).isEqualTo(first);
  }

  @Test
  void plugs_into_backtest_engine_buying_and_selling_at_next_open() {
    // Aperturas distintas por día para comprobar que se ejecuta en la apertura de t + 1.
    List<Candle> candles =
        TestCandles.of(
            new double[][] {
              {100, 100}, {101, 101}, {102, 102}, {103, 103}, {104, 104}, {105, 105}, {106, 106}
            });
    calculator.define(SHORT, series(null, 1.0, 2.0, 3.0, 2.0, 1.0, 1.0));
    calculator.define(LONG, series(null, null, 2.0, 2.0, 2.0, 2.0, 2.0));

    BacktestResult result =
        new BacktestEngine()
            .run(
                candles,
                strategy,
                parameters("SMA", SHORT, LONG),
                new BacktestSettings(10_000.0, 0.0));

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().get(0);
    assertThat(trade.entryDate()).isEqualTo(TestSimulations.START.plusDays(4));
    assertThat(trade.entryPrice()).isEqualTo(104.0);
    assertThat(trade.exitDate()).isEqualTo(TestSimulations.START.plusDays(6));
    assertThat(trade.exitPrice()).isEqualTo(106.0);
    assertThat(trade.closedAtEnd()).isFalse();
    assertThat(result.indicators())
        .extracting(IndicatorLine::label)
        .containsExactly("SMA 2", "SMA 3");
  }

  private StrategySignals evaluate(int candleCount, String type) {
    return strategy.evaluate(TestCandles.flat(candleCount, 100.0), parameters(type, SHORT, LONG));
  }

  private StrategyParameters parameters(String type, int shortWindow, int longWindow) {
    return StrategyParameters.resolve(
        strategy.descriptor(),
        Map.of(
            "maType", type,
            "shortWindow", String.valueOf(shortWindow),
            "longWindow", String.valueOf(longWindow)));
  }

  private StrategyParameters defaults() {
    return StrategyParameters.resolve(strategy.descriptor(), Map.of());
  }

  private static List<Double> series(Double... values) {
    return Arrays.asList(values);
  }

  private record Call(MovingAverageType type, int window, int candleCount) {}

  /**
   * Doble del puerto: series fijas por ventana; sin serie fijada, cumple el contrato devolviendo
   * {@code null} antes de {@code window − 1} y el cierre después.
   */
  private static final class StubCalculator implements MovingAverageCalculator {

    private final Map<Integer, List<Double>> seriesByWindow = new HashMap<>();
    private final List<Call> calls = new ArrayList<>();

    void define(int window, List<Double> values) {
      seriesByWindow.put(window, values);
    }

    List<Call> calls() {
      return calls;
    }

    @Override
    public List<Double> movingAverage(List<Candle> candles, MovingAverageType type, int window) {
      calls.add(new Call(type, window, candles.size()));
      List<Double> fixed = seriesByWindow.get(window);
      if (fixed != null) {
        return fixed;
      }
      List<Double> values = new ArrayList<>(candles.size());
      for (int i = 0; i < candles.size(); i++) {
        values.add(i < window - 1 ? null : candles.get(i).close());
      }
      return values;
    }
  }
}
