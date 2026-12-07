package com.simulator.domain.strategy.donchian;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.indicator.ChannelBound;
import com.simulator.domain.indicator.PriceChannelCalculator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.Signal;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DonchianBreakoutStrategyTest {

  private static final String NOT_ENOUGH_SESSIONS = "No hay suficientes sesiones para esta ventana";

  // Ejemplo trabajado del issue #50: entrada 3, salida 2, apertura = cierre.
  private static final int WORKED_ENTRY = 3;
  private static final int WORKED_EXIT = 2;
  private static final double[] WORKED_CLOSES = {10, 11, 12, 11, 13, 12, 10, 9, 11, 14};
  private static final List<Double> WORKED_UPPER =
      series(null, null, null, 12.0, 12.0, 13.0, 13.0, 13.0, 12.0, 11.0);
  private static final List<Double> WORKED_LOWER =
      series(null, null, 10.0, 11.0, 11.0, 11.0, 12.0, 10.0, 9.0, 9.0);

  private final StubCalculator calculator = new StubCalculator();
  private final DonchianBreakoutStrategy strategy = new DonchianBreakoutStrategy(calculator);

  @Test
  void describes_donchian_breakout_with_entry_and_exit_windows() {
    StrategyDescriptor descriptor = strategy.descriptor();

    assertThat(descriptor.id()).isEqualTo("donchian-breakout");
    assertThat(descriptor.name()).isEqualTo("Ruptura de canal Donchian");
    assertThat(descriptor.parameters())
        .containsExactly(
            new IntegerParameter("entryWindow", "Entrada", 20, 2, 250),
            new IntegerParameter("exitWindow", "Salida", 10, 2, 250));
  }

  @ParameterizedTest
  @CsvSource({"entryWindow, 1", "entryWindow, 251", "exitWindow, 1", "exitWindow, 251"})
  void rejects_windows_out_of_range(String name, String value) {
    StrategyDescriptor descriptor = strategy.descriptor();
    Map<String, String> raw = Map.of(name, value);

    assertThatThrownBy(() -> StrategyParameters.resolve(descriptor, raw))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class, e -> assertThat(e.parameter()).isEqualTo(name))
        .hasMessage("Debe estar entre 2 y 250");
  }

  @ParameterizedTest
  @CsvSource({"entryWindow, 2", "entryWindow, 250", "exitWindow, 2", "exitWindow, 250"})
  void accepts_window_range_bounds(String name, String value) {
    StrategyDescriptor descriptor = strategy.descriptor();
    Map<String, String> raw = Map.of(name, value);

    assertThatCode(() -> StrategyParameters.resolve(descriptor, raw)).doesNotThrowAnyException();
  }

  @Test
  void rejects_entry_window_without_enough_sessions() {
    List<Candle> candles = TestCandles.flat(20, 100.0);
    StrategyParameters parameters = parameters(20, 10);

    assertThatThrownBy(() -> strategy.evaluate(candles, parameters))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("entryWindow"))
        .hasMessage(NOT_ENOUGH_SESSIONS);
    assertThat(calculator.calls()).isEmpty();
  }

  @Test
  void accepts_entry_window_just_below_candle_count() {
    List<Candle> candles = TestCandles.flat(20, 100.0);
    StrategyParameters parameters = parameters(19, 10);

    assertThatCode(() -> strategy.evaluate(candles, parameters)).doesNotThrowAnyException();
  }

  @Test
  void rejects_exit_window_without_enough_sessions() {
    List<Candle> candles = TestCandles.flat(20, 100.0);
    StrategyParameters parameters = parameters(5, 20);

    assertThatThrownBy(() -> strategy.evaluate(candles, parameters))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("exitWindow"))
        .hasMessage(NOT_ENOUGH_SESSIONS);
  }

  @Test
  void checks_entry_window_before_exit_window() {
    List<Candle> candles = TestCandles.flat(20, 100.0);
    StrategyParameters parameters = parameters(20, 20);

    assertThatThrownBy(() -> strategy.evaluate(candles, parameters))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("entryWindow"))
        .hasMessage(NOT_ENOUGH_SESSIONS);
  }

  @Test
  void buys_on_close_above_upper_and_sells_on_close_below_lower_with_open_position() {
    defineWorkedExample();

    StrategySignals result =
        strategy.evaluate(candlesClosingAt(WORKED_CLOSES), parameters(WORKED_ENTRY, WORKED_EXIT));

    // t4: 13 > 12 compra; t5: 12 no baja de 11; t6: 10 < 12 vende; t9: 14 > 11 vuelve a comprar.
    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("....B.S..B"));
  }

  @Test
  void close_equal_to_the_channel_is_not_a_breakout() {
    calculator.define(ChannelBound.UPPER, 2, series(null, 10.0, 10.0, 10.0));
    calculator.define(ChannelBound.LOWER, 2, series(null, 9.0, 9.0, 9.0));

    StrategySignals result =
        strategy.evaluate(candlesClosingAt(new double[] {10, 10, 11, 9}), parameters(2, 2));

    // t1: 10 no supera 10; t3: 9 no cae por debajo de 9.
    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("..B."));
  }

  @Test
  void does_not_sell_without_open_position() {
    calculator.define(ChannelBound.UPPER, 2, series(null, 20.0, 20.0, 20.0));
    calculator.define(ChannelBound.LOWER, 2, series(null, 9.0, 9.0, 9.0));

    StrategySignals result =
        strategy.evaluate(candlesClosingAt(new double[] {10, 8, 7, 6}), parameters(2, 2));

    assertThat(result.signals()).containsOnly(Signal.NONE);
  }

  @Test
  void ignores_new_highs_while_long() {
    calculator.define(ChannelBound.UPPER, 2, series(null, 10.0, 10.0, 10.0));
    calculator.define(ChannelBound.LOWER, 2, series(null, 5.0, 5.0, 5.0));

    StrategySignals result =
        strategy.evaluate(candlesClosingAt(new double[] {10, 11, 12, 13}), parameters(2, 2));

    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals(".B.."));
  }

  @Test
  void signal_is_none_while_a_channel_line_is_missing() {
    calculator.define(ChannelBound.UPPER, 2, series(null, null, 10.0, 10.0, 10.0, 10.0));
    calculator.define(ChannelBound.LOWER, 4, series(null, null, null, null, 9.0, 9.0));

    StrategySignals result =
        strategy.evaluate(candlesClosingAt(new double[] {50, 50, 11, 5, 5, 5}), parameters(2, 4));

    // t0–t1: sin canal superior aunque el cierre sea alto; t3: sin canal inferior aunque caiga.
    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("..B.S."));
  }

  @Test
  void signals_alternate_starting_with_buy() {
    List<Candle> candles = randomWalk(300, 42L);
    PriceChannelCalculator previousClose =
        (input, bound, window) -> {
          List<Double> values = new ArrayList<>(input.size());
          values.add(null);
          for (int i = 1; i < input.size(); i++) {
            values.add(input.get(i - 1).close());
          }
          return values;
        };
    DonchianBreakoutStrategy walkStrategy = new DonchianBreakoutStrategy(previousClose);

    StrategySignals result = walkStrategy.evaluate(candles, parameters(2, 2));

    List<Signal> signals = result.signals();
    List<Double> upper = result.indicators().get(0).values();
    List<Double> lower = result.indicators().get(1).values();
    List<Signal> actions = new ArrayList<>();
    for (int t = 0; t < signals.size(); t++) {
      double close = candles.get(t).close();
      switch (signals.get(t)) {
        case BUY -> assertThat(close).isGreaterThan(upper.get(t));
        case SELL -> assertThat(close).isLessThan(lower.get(t));
        case NONE -> {}
      }
      if (signals.get(t) != Signal.NONE) {
        actions.add(signals.get(t));
      }
    }
    assertThat(actions).contains(Signal.BUY, Signal.SELL);
    for (int i = 0; i < actions.size(); i++) {
      assertThat(actions.get(i)).isEqualTo(i % 2 == 0 ? Signal.BUY : Signal.SELL);
    }
  }

  @Test
  void exposes_upper_and_lower_lines_labelled_by_window() {
    List<Double> upper = new ArrayList<>(nulls(20));
    List<Double> lower = new ArrayList<>(nulls(10));
    for (int i = 20; i < 30; i++) {
      upper.add(110.0 + i);
    }
    for (int i = 10; i < 30; i++) {
      lower.add(90.0 - i);
    }
    calculator.define(ChannelBound.UPPER, 20, upper);
    calculator.define(ChannelBound.LOWER, 10, lower);

    StrategySignals result = strategy.evaluate(TestCandles.flat(30, 100.0), defaults());

    assertThat(result.indicators())
        .containsExactly(
            new IndicatorLine("Máximo 20", upper), new IndicatorLine("Mínimo 10", lower));
    assertThat(result.indicators()).allSatisfy(line -> assertThat(line.values()).hasSize(30));
    assertThat(calculator.calls())
        .containsExactlyInAnyOrder(
            new Call(ChannelBound.UPPER, 20, 30), new Call(ChannelBound.LOWER, 10, 30));
  }

  @Test
  void same_inputs_give_identical_signals() {
    defineWorkedExample();
    List<Candle> candles = candlesClosingAt(WORKED_CLOSES);
    StrategyParameters parameters = parameters(WORKED_ENTRY, WORKED_EXIT);

    StrategySignals first = strategy.evaluate(candles, parameters);
    StrategySignals second = strategy.evaluate(candles, parameters);
    StrategySignals fresh = new DonchianBreakoutStrategy(calculator).evaluate(candles, parameters);

    assertThat(second).isEqualTo(first);
    assertThat(fresh).isEqualTo(first);
  }

  @Test
  void plugs_into_backtest_engine_buying_and_selling_at_next_open() {
    defineWorkedExample();

    BacktestResult result =
        new BacktestEngine()
            .run(
                candlesClosingAt(WORKED_CLOSES),
                strategy,
                parameters(WORKED_ENTRY, WORKED_EXIT),
                new BacktestSettings(10_000.0, 0.0));

    // La compra de t9 no se ejecuta: no hay apertura siguiente.
    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().get(0);
    assertThat(trade.entryDate()).isEqualTo(TestSimulations.START.plusDays(5));
    assertThat(trade.entryPrice()).isEqualTo(12.0);
    assertThat(trade.exitDate()).isEqualTo(TestSimulations.START.plusDays(7));
    assertThat(trade.exitPrice()).isEqualTo(9.0);
    assertThat(trade.closedAtEnd()).isFalse();
  }

  private void defineWorkedExample() {
    calculator.define(ChannelBound.UPPER, WORKED_ENTRY, WORKED_UPPER);
    calculator.define(ChannelBound.LOWER, WORKED_EXIT, WORKED_LOWER);
  }

  private StrategyParameters parameters(int entryWindow, int exitWindow) {
    return StrategyParameters.resolve(
        strategy.descriptor(),
        Map.of(
            "entryWindow", String.valueOf(entryWindow),
            "exitWindow", String.valueOf(exitWindow)));
  }

  private StrategyParameters defaults() {
    return StrategyParameters.resolve(strategy.descriptor(), Map.of());
  }

  private static List<Candle> candlesClosingAt(double[] closes) {
    double[][] openClose = new double[closes.length][];
    for (int i = 0; i < closes.length; i++) {
      openClose[i] = new double[] {closes[i], closes[i]};
    }
    return TestCandles.of(openClose);
  }

  private static List<Candle> randomWalk(int count, long seed) {
    SeededRandomProvider random = new SeededRandomProvider(seed);
    double[] closes = new double[count];
    closes[0] = 100.0;
    for (int t = 1; t < count; t++) {
      closes[t] = closes[t - 1] * Math.exp(0.02 * random.nextGaussian());
    }
    return candlesClosingAt(closes);
  }

  private static List<Double> series(Double... values) {
    return Arrays.asList(values);
  }

  private static List<Double> nulls(int count) {
    return Arrays.asList(new Double[count]);
  }

  private record Call(ChannelBound bound, int window, int candleCount) {}

  /**
   * Doble del puerto: líneas fijas por lado y ventana; sin línea fijada, cumple el contrato
   * devolviendo {@code null} antes de {@code window} y el cierre de la vela anterior después.
   */
  private static final class StubCalculator implements PriceChannelCalculator {

    private final Map<Call, List<Double>> lines = new HashMap<>();
    private final List<Call> calls = new ArrayList<>();

    void define(ChannelBound bound, int window, List<Double> values) {
      lines.put(new Call(bound, window, 0), values);
    }

    List<Call> calls() {
      return calls;
    }

    @Override
    public List<Double> channel(List<Candle> candles, ChannelBound bound, int window) {
      calls.add(new Call(bound, window, candles.size()));
      List<Double> fixed = lines.get(new Call(bound, window, 0));
      if (fixed != null) {
        return fixed;
      }
      List<Double> values = new ArrayList<>(candles.size());
      for (int i = 0; i < candles.size(); i++) {
        values.add(i < window ? null : candles.get(i - 1).close());
      }
      return values;
    }
  }
}
