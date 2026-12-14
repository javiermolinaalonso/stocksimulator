package com.simulator.domain.strategy.buythedip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.indicator.HighestCloseCalculator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BuyTheDipStrategyTest {

  // Los valores de las pruebas del motor son exactos en binario: no hace falta tolerancia.
  private static final BacktestSettings SETTINGS = new BacktestSettings(1000, 0, 1000);
  private static final int SESSIONS = 32;
  private static final int FIRST_DIP_SESSION = 10;

  private final StubCalculator calculator = new StubCalculator();
  private final BuyTheDipStrategy strategy = new BuyTheDipStrategy(calculator);

  @Test
  void describes_buy_the_dip_with_drawdown_and_peak_window() {
    StrategyDescriptor descriptor = strategy.descriptor();

    assertThat(descriptor.id()).isEqualTo("buy-the-dip");
    assertThat(descriptor.name()).isEqualTo("Compra tras caídas");
    assertThat(descriptor.parameters())
        .containsExactly(
            new PercentParameter("drawdown", "Caída desde máximos", 0.10, 0.01, 0.90),
            new IntegerParameter("peakWindow", "Ventana de máximos (sesiones)", 252, 20, 1260));
  }

  @ParameterizedTest
  @CsvSource({
    "drawdown, 0.009, Debe estar entre 1 % y 90 %",
    "drawdown, 0.91, Debe estar entre 1 % y 90 %",
    "drawdown, abc, Debe ser un número",
    "peakWindow, 19, Debe estar entre 20 y 1260",
    "peakWindow, 1261, Debe estar entre 20 y 1260",
    "peakWindow, abc, Debe ser un número entero"
  })
  void rejects_parameters_out_of_range(String name, String value, String message) {
    StrategyDescriptor descriptor = strategy.descriptor();
    Map<String, String> raw = Map.of(name, value);

    assertThatThrownBy(() -> StrategyParameters.resolve(descriptor, raw))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class, e -> assertThat(e.parameter()).isEqualTo(name))
        .hasMessage(message);
  }

  @ParameterizedTest
  @CsvSource({"drawdown, 0.01", "drawdown, 0.9", "peakWindow, 20", "peakWindow, 1260"})
  void accepts_parameter_bounds(String name, String value) {
    StrategyDescriptor descriptor = strategy.descriptor();
    Map<String, String> raw = Map.of(name, value);

    assertThatCode(() -> StrategyParameters.resolve(descriptor, raw)).doesNotThrowAnyException();
  }

  @Test
  void buys_when_drawdown_exceeds_threshold_strictly() {
    List<Candle> candles = TestCandles.closingAt(100, 95, 90, 89.99, 105, 94, 94.5, 100);
    calculator.fix(100, 100, 100, 100, 105, 105, 105, 105);

    StrategySignals result = strategy.evaluate(candles, parameters("0.1", "20"));

    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals("...B.B.."));
  }

  @Test
  void buys_on_every_session_while_the_drawdown_lasts() {
    List<Candle> candles = TestCandles.closingAt(100, 80, 80, 80, 100);
    calculator.fix(100, 100, 100, 100, 100);

    StrategySignals result = strategy.evaluate(candles, parameters("0.1", "20"));

    assertThat(result.signals()).isEqualTo(ScriptedStrategy.signals(".BBB."));
  }

  @Test
  void never_emits_sell() {
    List<List<Candle>> paths = TestCandles.simulated(3, 504);

    for (List<Candle> candles : paths) {
      List<Signal> signals = strategy.evaluate(candles, parameters("0.1", "20")).signals();

      double peak = 0;
      for (int t = 0; t < candles.size(); t++) {
        double close = candles.get(t).close();
        peak = Math.max(peak, close);
        Signal expected = (peak - close) / peak > 0.10 ? Signal.BUY : Signal.NONE;
        assertThat(signals.get(t)).as("session %d", t).isEqualTo(expected);
      }
      assertThat(signals).doesNotContain(Signal.SELL);
    }
  }

  @Test
  void passes_the_peak_window_to_the_calculator_and_draws_its_line() {
    List<Candle> candles = TestCandles.closingAt(100, 100, 100);
    calculator.fix(100, 100, 100);

    StrategySignals result = strategy.evaluate(candles, parameters("0.1", "37"));

    assertThat(calculator.windows()).containsExactly(37);
    assertThat(result.indicators())
        .containsExactly(new IndicatorLine("Máximo 37", List.of(100.0, 100.0, 100.0)));
  }

  @Test
  void same_inputs_give_identical_signals() {
    List<Candle> candles = TestCandles.simulated(1, 300).get(0);
    StrategyParameters parameters = parameters("0.05", "20");

    StrategySignals first = strategy.evaluate(candles, parameters);
    StrategySignals second = strategy.evaluate(candles, parameters);
    StrategySignals fresh =
        new BuyTheDipStrategy(new StubCalculator()).evaluate(candles, parameters);

    assertThat(second).isEqualTo(first);
    assertThat(fresh).isEqualTo(first);
  }

  @Test
  void rejects_null_calculator() {
    assertThatThrownBy(() -> new BuyTheDipStrategy(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void invests_accumulated_cash_at_the_next_open_and_each_contribution_while_the_drawdown_lasts() {
    List<Candle> candles = dipFrom(FIRST_DIP_SESSION, SESSIONS);

    BacktestResult result = run(candles);

    // Cada compra es su propia operación: capital + abono de enero y, aparte, el de febrero.
    assertThat(result.trades()).hasSize(2);
    assertBuy(result.trades().get(0), candles.get(11), 25.0, 2000.0);
    assertBuy(result.trades().get(1), candles.get(30), 12.5, 1000.0);
    assertThat(result.metrics().uninvestedCash()).isZero();
    assertThat(result.metrics().finalCapital()).isEqualTo(3000.0);
  }

  @Test
  void a_monthly_contribution_makes_one_trade_per_purchase_after_a_long_wait() {
    LocalDate dipStart = LocalDate.of(2027, 3, 20);
    int sessions = (int) ChronoUnit.DAYS.between(TestSimulations.START, LocalDate.of(2027, 5, 11));
    int first = (int) ChronoUnit.DAYS.between(TestSimulations.START, dipStart);
    List<Candle> candles = dipFrom(first, sessions);
    double[] peak = new double[sessions];
    Arrays.fill(peak, 100.0);
    calculator.fix(peak);

    BacktestResult result =
        new BacktestEngine()
            .run(candles, strategy, parameters("0.1", "20"), new BacktestSettings(0, 0, 500));

    // 15 aportaciones (enero de 2026 a marzo de 2027) esperan a la caída: la primera compra es de
    // 7.500 y las de abril y mayo, de 500 cada una.
    assertThat(result.trades()).hasSize(3);
    assertBuy(result.trades().get(0), candles.get(first + 1), 93.75, 7500.0);
    assertBuy(result.trades().get(1), candles.get(first + 12), 6.25, 500.0);
    assertBuy(result.trades().get(2), candles.get(first + 42), 6.25, 500.0);
    assertThat(result.metrics().uninvestedCash()).isZero();
    assertThat(result.metrics().finalCapital()).isEqualTo(8500.0);
  }

  private static void assertBuy(Trade trade, Candle entry, double shares, double invested) {
    assertThat(trade.entryDate()).isEqualTo(entry.date());
    assertThat(trade.entryPrice()).isEqualTo(80.0);
    assertThat(trade.shares()).isEqualTo(shares);
    assertThat(trade.entryCapital()).isEqualTo(invested);
    assertThat(trade.closedAtEnd()).isTrue();
  }

  @Test
  void keeps_contributions_as_cash_without_a_drawdown() {
    BacktestResult result = run(TestCandles.flat(SESSIONS, 100.0));

    assertThat(result.trades()).isEmpty();
    assertThat(result.metrics().uninvestedCash()).isEqualTo(3000.0);
    assertThat(result.metrics().finalCapital()).isEqualTo(3000.0);
  }

  @Test
  void keeps_a_contribution_as_cash_once_the_drawdown_is_over() {
    double[] closes = new double[SESSIONS];
    for (int i = 0; i < SESSIONS; i++) {
      closes[i] = i >= FIRST_DIP_SESSION && i < 20 ? 80 : 100;
    }

    BacktestResult result = run(TestCandles.closingAt(closes));

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().get(0);
    assertThat(trade.shares()).isEqualTo(25.0);
    assertThat(trade.entryCapital()).isEqualTo(2000.0);
    assertThat(result.metrics().uninvestedCash()).isEqualTo(1000.0);
    assertThat(result.metrics().finalCapital()).isEqualTo(3500.0);
  }

  private BacktestResult run(List<Candle> candles) {
    double[] peak = new double[candles.size()];
    Arrays.fill(peak, 100.0);
    calculator.fix(peak);
    return new BacktestEngine().run(candles, strategy, parameters("0.1", "20"), SETTINGS);
  }

  private static List<Candle> dipFrom(int first, int count) {
    double[] closes = new double[count];
    for (int i = 0; i < count; i++) {
      closes[i] = i >= first ? 80 : 100;
    }
    return TestCandles.closingAt(closes);
  }

  private StrategyParameters parameters(String drawdown, String peakWindow) {
    return StrategyParameters.resolve(
        strategy.descriptor(), Map.of("drawdown", drawdown, "peakWindow", peakWindow));
  }

  // Devuelve los máximos fijados por el test o, sin ellos, el máximo acumulado desde la vela 0.
  private static final class StubCalculator implements HighestCloseCalculator {

    private List<Double> fixed;
    private final List<Integer> windows = new ArrayList<>();

    void fix(double... peaks) {
      fixed = Arrays.stream(peaks).boxed().toList();
    }

    List<Integer> windows() {
      return windows;
    }

    @Override
    public List<Double> highestClose(List<Candle> candles, int window) {
      windows.add(window);
      if (fixed != null) {
        return fixed;
      }
      List<Double> peaks = new ArrayList<>(candles.size());
      double peak = 0;
      for (Candle candle : candles) {
        peak = Math.max(peak, candle.close());
        peaks.add(peak);
      }
      return peaks;
    }
  }
}
