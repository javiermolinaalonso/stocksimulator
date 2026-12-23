package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.Signal;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class BacktestEngineTest {

  // 1e-9 relativo (feature #1) = 1e-7 %.
  private static final double REL_PERCENT = 1e-7;

  private static final double CAPITAL = 1000.0;

  // Scripts de ScriptedStrategy: un carácter por vela, 'B' = BUY, 'S' = SELL, '.' = NONE.
  private static final List<Candle> BASE =
      TestCandles.of(new double[][] {{10, 10}, {10, 11}, {12, 13}, {13, 14}, {15, 15}, {15, 16}});

  // Sesiones 0-29 planas a 10, la 30 (2026-02-01, primera de febrero) cae a 8 y la 31 sube a 9.
  private static final List<Candle> MONTHLY = monthlyCandles();

  private final BacktestEngine engine = new BacktestEngine();

  private static List<Candle> monthlyCandles() {
    return monthlyCandlesClosingAt(9.0);
  }

  private static List<Candle> monthlyCandlesClosingAt(double lastClose) {
    double[][] openClose = new double[32][];
    Arrays.fill(openClose, new double[] {10, 10});
    openClose[30] = new double[] {8, 8};
    openClose[31] = new double[] {8, lastClose};
    return TestCandles.of(openClose);
  }

  private BacktestResult run(String script, double commissionPercent) {
    return run(BASE, ScriptedStrategy.of(script), commissionPercent);
  }

  private BacktestResult run(List<Candle> candles, ScriptedStrategy strategy, double commission) {
    return engine.run(
        candles, strategy, ScriptedStrategy.PARAMETERS, new BacktestSettings(CAPITAL, commission));
  }

  private static IndicatorLine line(String label, Double... values) {
    return new IndicatorLine(label, Arrays.asList(values));
  }

  @Test
  void buy_signal_executes_at_next_open() {
    Trade trade = run(".B....", 0.0).trades().getFirst();

    assertThat(trade.entryDate()).isEqualTo(BASE.get(2).date());
    assertThat(trade.entryPrice()).isEqualTo(12.0);
    assertThat(trade.entryCapital()).isEqualTo(CAPITAL);
    // Todo el capital, con participaciones fraccionarias: 1000 / 12.
    assertThat(trade.shares()).isCloseTo(83.33333333333333, withinPercentage(REL_PERCENT));
  }

  @Test
  void sell_signal_executes_at_next_open() {
    BacktestResult result = run(".B.S..", 0.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.exitDate()).isEqualTo(BASE.get(4).date());
    assertThat(trade.exitPrice()).isEqualTo(15.0);
    // (1000 / 12) x 15.
    assertThat(trade.exitCapital()).isCloseTo(1250.0, withinPercentage(REL_PERCENT));
    assertThat(trade.profit()).isCloseTo(250.0, withinPercentage(REL_PERCENT));
    assertThat(trade.closedAtEnd()).isFalse();
  }

  @Test
  void commission_is_charged_on_both_executions() {
    Trade trade = run(".B.S..", 1.0).trades().getFirst();

    // Compra 1000 / (12 x 1.01); venta x 15 x 0.99 = 14850 / 12.12.
    assertThat(trade.shares()).isCloseTo(1000.0 / 12.12, withinPercentage(REL_PERCENT));
    assertThat(trade.exitCapital()).isCloseTo(1225.2475247524753, withinPercentage(REL_PERCENT));
    assertThat(trade.profit()).isCloseTo(225.2475247524753, withinPercentage(REL_PERCENT));
  }

  @Test
  void signal_on_last_candle_is_ignored() {
    BacktestResult result = run(".....B", 0.0);

    assertThat(result.trades()).isEmpty();
    assertThat(result.metrics().finalCapital()).isEqualTo(CAPITAL);
  }

  @Test
  void open_position_is_closed_at_last_close() {
    BacktestResult result = run(".B....", 0.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.exitDate()).isEqualTo(BASE.get(5).date());
    assertThat(trade.exitPrice()).isEqualTo(16.0);
    assertThat(trade.closedAtEnd()).isTrue();
    // (1000 / 12) x 16.
    assertThat(trade.exitCapital()).isCloseTo(1333.3333333333333, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().finalCapital())
        .isCloseTo(1333.3333333333333, withinPercentage(REL_PERCENT));
  }

  @Test
  void sell_signal_on_last_candle_does_not_prevent_closing_at_end() {
    Trade trade = run(".B...S", 0.0).trades().getFirst();

    assertThat(trade.exitDate()).isEqualTo(BASE.get(5).date());
    assertThat(trade.exitPrice()).isEqualTo(16.0);
    assertThat(trade.closedAtEnd()).isTrue();
  }

  @Test
  void buy_executed_on_last_open_is_closed_the_same_day() {
    Trade trade = run("....B.", 1.0).trades().getFirst();

    assertThat(trade.entryDate()).isEqualTo(BASE.get(5).date());
    assertThat(trade.exitDate()).isEqualTo(BASE.get(5).date());
    assertThat(trade.entryPrice()).isEqualTo(15.0);
    assertThat(trade.exitPrice()).isEqualTo(16.0);
    assertThat(trade.closedAtEnd()).isTrue();
    // 1000 / (15 x 1.01) x 16 x 0.99 = 15840 / 15.15.
    assertThat(trade.exitCapital()).isCloseTo(15840.0 / 15.15, withinPercentage(REL_PERCENT));
  }

  @Test
  void redundant_signals_are_ignored() {
    BacktestResult result = run(".BBSS.", 0.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.entryDate()).isEqualTo(BASE.get(2).date());
    assertThat(trade.exitDate()).isEqualTo(BASE.get(4).date());
    assertThat(trade.closedAtEnd()).isFalse();
  }

  @Test
  void capital_is_reinvested_between_trades() {
    BacktestResult result = run(".BSBS.", 0.0);

    assertThat(result.trades()).hasSize(2);
    Trade first = result.trades().get(0);
    Trade second = result.trades().get(1);
    // 1ª: compra d2 a 12, vende d3 a 13 → (1000 / 12) x 13.
    assertThat(first.exitDate()).isEqualTo(BASE.get(3).date());
    assertThat(first.exitPrice()).isEqualTo(13.0);
    assertThat(first.exitCapital()).isCloseTo(1083.3333333333333, withinPercentage(REL_PERCENT));
    // 2ª: reinvierte todo lo obtenido; compra d4 a 15 y vende d5 a 15.
    assertThat(second.entryDate()).isEqualTo(BASE.get(4).date());
    assertThat(second.entryCapital()).isEqualTo(first.exitCapital());
    assertThat(second.entryPrice()).isEqualTo(15.0);
    assertThat(second.exitDate()).isEqualTo(BASE.get(5).date());
    assertThat(second.exitPrice()).isEqualTo(15.0);
    assertThat(second.closedAtEnd()).isFalse();
    assertThat(second.profit()).isZero();
    assertThat(result.metrics().tradeCount()).isEqualTo(2);
    assertThat(result.metrics().winningTrades()).isEqualTo(1);
    assertThat(result.metrics().winRate().getAsDouble())
        .isCloseTo(0.5, withinPercentage(REL_PERCENT));
  }

  @Test
  void equity_curve_feeds_metrics() {
    BacktestMetrics metrics = run(".B.S..", 0.0).metrics();

    assertThat(metrics.initialCapital()).isEqualTo(CAPITAL);
    assertThat(metrics.finalCapital()).isCloseTo(1250.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.totalReturn()).isCloseTo(0.25, withinPercentage(REL_PERCENT));
    // 16 / 10 - 1.
    assertThat(metrics.dcaReturn()).isCloseTo(0.6, withinPercentage(REL_PERCENT));
    // 1250 - 1600.
    assertThat(metrics.dcaDifference()).isCloseTo(-350.0, withinPercentage(REL_PERCENT));
    // Equity [1000, 1000, 1083.3, 1166.7, 1250, 1250]: nunca cae.
    assertThat(metrics.maxDrawdown()).isZero();
  }

  @Test
  void drawdown_is_measured_on_daily_close_equity() {
    List<Candle> candles =
        TestCandles.of(new double[][] {{10, 10}, {10, 8}, {8, 12}, {12, 6}, {6, 6}});

    BacktestResult result = run(candles, ScriptedStrategy.of("B...."), 0.0);

    // 100 acciones compradas a 10 en d1 → equity [1000, 800, 1200, 600, 600].
    // Si se valorase en apertura o solo en las operaciones, el pico 1200 no aparecería.
    assertThat(result.trades().getFirst().shares()).isCloseTo(100.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().maxDrawdown()).isCloseTo(0.5, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().finalCapital()).isCloseTo(600.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void no_signals_means_no_trades() {
    BacktestResult result = run("......", 0.0);

    assertThat(result.trades()).isEmpty();
    assertThat(result.metrics().tradeCount()).isZero();
    assertThat(result.metrics().finalCapital()).isEqualTo(CAPITAL);
    assertThat(result.metrics().totalReturn()).isZero();
    assertThat(result.metrics().winRate()).isEmpty();
    assertThat(result.metrics().maxDrawdown()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {".S....", "S.S.S.", "S....B"})
  void sell_without_position_is_ignored(String script) {
    BacktestResult result = run(script, 1.0);

    assertThat(result.trades()).isEmpty();
    assertThat(result.metrics().finalCapital()).isEqualTo(CAPITAL);
  }

  @Test
  void same_inputs_give_identical_result() {
    List<Signal> signals = ScriptedStrategy.signals(".BSB.S");
    List<IndicatorLine> indicators = List.of(line("Line", null, 1.0, 2.0, 3.0, 4.0, 5.0));

    BacktestResult first = run(BASE, new ScriptedStrategy(signals, indicators), 1.0);
    BacktestResult second = run(BASE, new ScriptedStrategy(signals, indicators), 1.0);

    assertThat(first.trades()).isNotEmpty();
    assertThat(second).isEqualTo(first);
  }

  @Test
  void returns_strategy_indicators_untouched() {
    List<IndicatorLine> indicators =
        List.of(
            line("Short", null, 10.5, 12.0, 13.5, 14.5, 15.5),
            line("Long", null, null, 11.333333333333334, 12.666666666666666, 14.0, 15.0));

    BacktestResult result =
        run(BASE, new ScriptedStrategy(ScriptedStrategy.signals(".B.S.."), indicators), 0.0);

    assertThat(result.indicators()).isEqualTo(indicators);
  }

  @Test
  void passes_candles_and_parameters_to_strategy() {
    ScriptedStrategy strategy = ScriptedStrategy.of("......");

    run(BASE, strategy, 0.0);

    assertThat(strategy.receivedCandles()).isEqualTo(BASE);
    assertThat(strategy.receivedParameters()).isSameAs(ScriptedStrategy.PARAMETERS);
  }

  @Test
  void result_lists_are_immutable() {
    BacktestResult result =
        run(
            BASE,
            new ScriptedStrategy(
                ScriptedStrategy.signals(".B.S.."),
                List.of(line("Line", 1.0, 1.0, 1.0, 1.0, 1.0, 1.0))),
            0.0);

    assertThatThrownBy(() -> result.trades().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> result.indicators().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> result.contributions().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> result.equity().strategy().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> result.equity().dca().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> result.equity().contributed().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {".....", ".......", ""})
  void rejects_signals_with_different_length_than_candles(String script) {
    assertThatThrownBy(() -> run(script, 0.0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_empty_candles() {
    assertThatThrownBy(() -> run(List.of(), ScriptedStrategy.of(""), 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private BacktestResult runMonthly(String script, double capital, double contribution) {
    return engine.run(
        MONTHLY,
        ScriptedStrategy.of(script),
        ScriptedStrategy.PARAMETERS,
        new BacktestSettings(capital, 0.0, contribution));
  }

  // 32 sesiones: BUY en la 29 se ejecuta al open de la 30 (2026-02-01), primera sesión de febrero.
  private static String monthlyScript(int... buyOrSellAt) {
    return scriptWith(MONTHLY.size(), buyOrSellAt);
  }

  private static String scriptWith(int length, int... buyAt) {
    char[] signals = new char[length];
    Arrays.fill(signals, '.');
    for (int index : buyAt) {
      signals[index] = 'B';
    }
    return new String(signals);
  }

  @Test
  void credits_the_contribution_before_the_session_orders() {
    BacktestResult result = runMonthly(monthlyScript(29), CAPITAL, 1000.0);

    Trade trade = result.trades().getFirst();
    assertThat(trade.entryDate()).isEqualTo(MONTHLY.get(30).date());
    assertThat(trade.entryPrice()).isEqualTo(8.0);
    assertThat(trade.shares()).isCloseTo(375.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().finalCapital()).isCloseTo(3375.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void buy_invests_the_accumulated_contributions() {
    BacktestResult result = runMonthly(monthlyScript(29), CAPITAL, 1000.0);

    assertThat(result.trades()).hasSize(1);
    assertThat(result.trades().getFirst().entryCapital())
        .isCloseTo(3000.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void sell_leaves_later_contributions_as_cash_until_the_next_buy() {
    char[] signals = monthlyScript(0).toCharArray();
    signals[1] = 'S';

    BacktestResult result = runMonthly(new String(signals), CAPITAL, 1000.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.shares()).isCloseTo(200.0, withinPercentage(REL_PERCENT));
    assertThat(trade.exitCapital()).isCloseTo(2000.0, withinPercentage(REL_PERCENT));
    assertThat(trade.closedAtEnd()).isFalse();
    assertThat(result.metrics().finalCapital()).isCloseTo(3000.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void buy_with_an_open_position_is_its_own_trade() {
    BacktestResult result = runMonthly(monthlyScript(0, 29), CAPITAL, 1000.0);

    assertThat(result.trades()).hasSize(2);
    // Efectivo acumulado de la sesión 1 (capital + abono de enero), no el de las dos compras.
    assertMonthlyLot(result.trades().get(0), 1, 10.0, 200.0, 2000.0, 1800.0, true);
    assertMonthlyLot(result.trades().get(1), 30, 8.0, 125.0, 1000.0, 1125.0, true);
    assertThat(result.metrics().finalCapital()).isCloseTo(2925.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().tradeCount()).isEqualTo(2);
    assertThat(result.metrics().winningTrades()).isEqualTo(1);
  }

  @Test
  void sell_closes_every_lot_on_the_same_session() {
    char[] signals = monthlyScript(0, 29).toCharArray();
    signals[30] = 'S';

    BacktestResult result = runMonthly(new String(signals), CAPITAL, 1000.0);

    // La venta de la sesión 30 se ejecuta al open de la 31, a 8.
    assertThat(result.trades()).hasSize(2);
    assertLotExit(result.trades().get(0), 31, 8.0, 1600.0, false);
    assertLotExit(result.trades().get(1), 31, 8.0, 1000.0, false);
    assertThat(result.metrics().finalCapital()).isCloseTo(2600.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().uninvestedCash()).isCloseTo(2600.0, withinPercentage(REL_PERCENT));
  }

  private static void assertMonthlyLot(
      Trade trade,
      int entry,
      double price,
      double shares,
      double invested,
      double proceeds,
      boolean closedAtEnd) {
    assertThat(trade.entryDate()).isEqualTo(MONTHLY.get(entry).date());
    assertThat(trade.entryPrice()).isEqualTo(price);
    assertThat(trade.shares()).isCloseTo(shares, withinPercentage(REL_PERCENT));
    assertThat(trade.entryCapital()).isCloseTo(invested, withinPercentage(REL_PERCENT));
    assertLotExit(trade, 31, 9.0, proceeds, closedAtEnd);
  }

  private static void assertLotExit(
      Trade trade, int exit, double price, double proceeds, boolean closedAtEnd) {
    assertThat(trade.exitDate()).isEqualTo(MONTHLY.get(exit).date());
    assertThat(trade.exitPrice()).isEqualTo(price);
    assertThat(trade.exitCapital()).isCloseTo(proceeds, withinPercentage(REL_PERCENT));
    assertThat(trade.closedAtEnd()).isEqualTo(closedAtEnd);
  }

  static Stream<List<Candle>> simulatedPaths() {
    return TestCandles.simulated(3, 504).stream();
  }

  @ParameterizedTest
  @MethodSource("simulatedPaths")
  void entry_capitals_add_up_to_the_invested_cash(List<Candle> candles) {
    char[] signals = new char[candles.size()];
    Arrays.fill(signals, '.');
    for (int i = 0; i < signals.length; i += 15) {
      signals[i] = 'B';
    }

    BacktestResult result =
        engine.run(
            candles,
            ScriptedStrategy.of(new String(signals)),
            ScriptedStrategy.PARAMETERS,
            new BacktestSettings(0.0, 0.1, 500.0));

    List<Trade> trades = result.trades();
    BacktestMetrics metrics = result.metrics();
    assertThat(trades.size()).isGreaterThan(1);
    for (int i = 1; i < trades.size(); i++) {
      assertThat(trades.get(i).entryDate()).isAfter(trades.get(i - 1).entryDate());
    }
    assertThat(trades)
        .allSatisfy(trade -> {
          assertThat(trade.exitDate()).isEqualTo(candles.getLast().date());
          assertThat(trade.closedAtEnd()).isTrue();
        });
    double invested = trades.stream().mapToDouble(Trade::entryCapital).sum();
    assertThat(invested)
        .isCloseTo(
            metrics.contributedCapital() - metrics.uninvestedCash(), withinPercentage(REL_PERCENT));
    assertThat(metrics.tradeCount()).isEqualTo(trades.size());
    assertThat(metrics.winningTrades()).isEqualTo(trades.stream().filter(Trade::isWinner).count());
  }

  @Test
  void zero_initial_capital_buys_with_the_first_contribution() {
    BacktestResult result = runMonthly(monthlyScript(0), 0.0, 500.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.entryDate()).isEqualTo(MONTHLY.get(1).date());
    assertThat(trade.shares()).isCloseTo(50.0, withinPercentage(REL_PERCENT));
    // La aportación de febrero queda en efectivo: 50 x 9 + 500.
    assertThat(result.metrics().finalCapital()).isCloseTo(950.0, withinPercentage(REL_PERCENT));
  }

  @ParameterizedTest
  @ValueSource(strings = {".B....", ".B.S..", ".BSBS.", "....B.", ".BBSS.", "S.S.S.", "B....."})
  void zero_contribution_matches_two_argument_settings(String script) {
    BacktestResult twoArguments = run(script, 0.1);
    BacktestResult explicitZero =
        engine.run(
            BASE,
            ScriptedStrategy.of(script),
            ScriptedStrategy.PARAMETERS,
            new BacktestSettings(CAPITAL, 0.1, 0.0));

    assertThat(explicitZero).isEqualTo(twoArguments);
  }

  @Test
  void contributions_are_deterministic() {
    String script = monthlyScript(0, 29);

    assertThat(runMonthly(script, CAPITAL, 1000.0)).isEqualTo(runMonthly(script, CAPITAL, 1000.0));
  }

  private BacktestMetrics monthlyMetrics(String script, double capital, double contribution) {
    return runMonthly(script, capital, contribution).metrics();
  }

  @Test
  void drawdown_uses_the_time_weighted_index_not_the_deposits() {
    // La equity bruta (2000, 2600, 2800) nunca cae; el índice por participación cae 20 %.
    assertThat(monthlyMetrics(monthlyScript(0), CAPITAL, 1000.0).maxDrawdown())
        .isCloseTo(0.2, withinPercentage(REL_PERCENT));
  }

  @Test
  void reports_contributed_capital_profit_and_return() {
    BacktestMetrics metrics = monthlyMetrics(monthlyScript(0), CAPITAL, 1000.0);

    assertThat(metrics.contributedCapital()).isCloseTo(3000.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.finalCapital()).isCloseTo(2800.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.profit()).isCloseTo(-200.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.totalReturn()).isCloseTo(-200.0 / 3000.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void uninvested_cash_is_the_idle_cash_at_the_last_close() {
    // El abono de la sesión 30 no se invirtió.
    assertThat(monthlyMetrics(monthlyScript(0), CAPITAL, 1000.0).uninvestedCash())
        .isCloseTo(1000.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void uninvested_cash_is_zero_when_every_contribution_was_invested() {
    assertThat(monthlyMetrics(monthlyScript(0, 29), CAPITAL, 1000.0).uninvestedCash()).isZero();
  }

  @Test
  void uninvested_cash_includes_proceeds_of_a_sale() {
    char[] signals = monthlyScript(0).toCharArray();
    signals[1] = 'S';

    assertThat(monthlyMetrics(new String(signals), CAPITAL, 1000.0).uninvestedCash())
        .isCloseTo(3000.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void uninvested_cash_is_the_initial_capital_without_signals_or_contributions() {
    assertThat(run("......", 0.0).metrics().uninvestedCash()).isEqualTo(CAPITAL);
  }

  @Test
  void dca_buys_each_contribution_at_its_session_open() {
    // 200 acciones a 10 en la sesión 0 (capital + primer abono) y 125 a 8 en la 30.
    BacktestMetrics metrics = monthlyMetrics(monthlyScript(0), CAPITAL, 1000.0);

    assertThat(metrics.dcaFinalCapital()).isCloseTo(325.0 * 9.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaReturn()).isCloseTo(-0.025, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaDifference()).isCloseTo(-125.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_ignores_the_strategy_signals() {
    assertThat(monthlyMetrics(monthlyScript(), CAPITAL, 1000.0).dcaFinalCapital())
        .isCloseTo(2925.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_pays_commission_like_the_strategy() {
    BacktestResult result =
        engine.run(
            MONTHLY,
            ScriptedStrategy.of(monthlyScript(0)),
            ScriptedStrategy.PARAMETERS,
            new BacktestSettings(CAPITAL, 1.0, 1000.0));

    // 2000 / 10.1 + 1000 / 8.08 acciones, liquidadas a 9 con 1 % de comisión.
    assertThat(result.metrics().dcaFinalCapital())
        .isCloseTo(321.78217821782175 * 9.0 * 0.99, withinPercentage(REL_PERCENT));
  }

  private static double holdReturn(List<Candle> candles) {
    BacktestSettings settings = new BacktestSettings(CAPITAL, 0.1);
    return settings.proceeds(
                settings.sharesBought(CAPITAL, candles.getFirst().open()),
                candles.getLast().close())
            / CAPITAL
        - 1.0;
  }

  @Test
  void zero_initial_capital_reports_finite_metrics() {
    BacktestMetrics metrics = monthlyMetrics(monthlyScript(0), 0.0, 500.0);

    assertThat(metrics.contributedCapital()).isCloseTo(1000.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.finalCapital()).isCloseTo(950.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.totalReturn()).isCloseTo(-0.05, withinPercentage(REL_PERCENT));
    assertThat(metrics.maxDrawdown()).isCloseTo(0.2, withinPercentage(REL_PERCENT));
    assertThat(metrics.uninvestedCash()).isCloseTo(500.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaFinalCapital()).isCloseTo(1012.5, withinPercentage(REL_PERCENT));
  }

  @ParameterizedTest
  @ValueSource(strings = {"......", ".B....", ".B.S..", ".BSBS.", "B.....", "S.S.S."})
  void dca_without_contributions_buys_at_the_first_open_and_holds(String script) {
    BacktestMetrics metrics = run(script, 0.1).metrics();

    assertThat(metrics.dcaReturn()).isEqualTo(holdReturn(BASE));
    assertThat(metrics.contributedCapital()).isEqualTo(metrics.initialCapital());
  }

  @Test
  void dca_without_contributions_holds_on_simulated_paths() {
    for (List<Candle> candles : TestCandles.simulated(3, 504)) {
      BacktestMetrics metrics =
          run(candles, ScriptedStrategy.of(scriptWith(504, 20, 200, 400)), 0.1).metrics();

      assertThat(metrics.dcaReturn()).isEqualTo(holdReturn(candles));
      assertThat(metrics.contributedCapital()).isEqualTo(metrics.initialCapital());
    }
  }

  private static double sum(List<Contribution> contributions) {
    double total = 0.0;
    for (Contribution contribution : contributions) {
      total += contribution.amount();
    }
    return total;
  }

  private static void assertContributions(BacktestResult result, List<Contribution> expected) {
    assertThat(result.contributions()).isEqualTo(expected);
    assertThat(sum(result.contributions())).isEqualTo(result.metrics().contributedCapital());
  }

  @Test
  void contributions_list_the_initial_capital_plus_each_monthly_contribution() {
    BacktestResult result = runMonthly(monthlyScript(29), CAPITAL, 1000.0);

    assertContributions(
        result,
        List.of(
            new Contribution(MONTHLY.get(0).date(), 2000.0),
            new Contribution(MONTHLY.get(30).date(), 1000.0)));
  }

  @Test
  void without_monthly_contribution_only_the_initial_capital_is_listed() {
    assertContributions(run("......", 0.0), List.of(new Contribution(BASE.get(0).date(), CAPITAL)));
  }

  @Test
  void zero_initial_capital_lists_only_the_monthly_contributions() {
    assertContributions(
        runMonthly(monthlyScript(), 0.0, 500.0),
        List.of(
            new Contribution(MONTHLY.get(0).date(), 500.0),
            new Contribution(MONTHLY.get(30).date(), 500.0)));
  }

  static Stream<Arguments> candlePaths() {
    return Stream.of(
        Arguments.of("base", BASE),
        Arguments.of("monthly", MONTHLY),
        Arguments.of("simulated", TestCandles.simulated(1, 504).getFirst()));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("candlePaths")
  void equity_series_have_one_value_per_candle(String name, List<Candle> candles) {
    EquityCurve equity =
        engine
            .run(
                candles,
                ScriptedStrategy.of(scriptWith(candles.size())),
                ScriptedStrategy.PARAMETERS,
                new BacktestSettings(CAPITAL, 0.0, 100.0))
            .equity();

    assertThat(equity.strategy()).hasSize(candles.size());
    assertThat(equity.dca()).hasSize(candles.size());
    assertThat(equity.contributed()).hasSize(candles.size());
  }

  @Test
  void equity_series_follow_cash_position_and_contributions() {
    EquityCurve equity = runMonthly(monthlyScript(29), CAPITAL, 1000.0).equity();

    for (int t = 0; t < MONTHLY.size(); t++) {
      boolean afterFebruary = t >= 30;
      double strategy = t < 30 ? 2000.0 : t == 30 ? 3000.0 : 3375.0;
      double dca = t < 30 ? 2000.0 : t == 30 ? 2600.0 : 2925.0;
      assertThat(equity.contributed().get(t)).isEqualTo(afterFebruary ? 3000.0 : 2000.0);
      assertThat(equity.strategy().get(t)).isCloseTo(strategy, withinPercentage(REL_PERCENT));
      assertThat(equity.dca().get(t)).isCloseTo(dca, withinPercentage(REL_PERCENT));
    }
  }

  @Test
  void open_position_is_valued_at_each_close() {
    List<Double> strategy = run("B.....", 0.0).equity().strategy();

    assertThat(strategy).hasSize(6);
    double[] expected = {1000, 1100, 1300, 1400, 1500, 1600};
    for (int t = 0; t < expected.length; t++) {
      assertThat(strategy.get(t)).isCloseTo(expected[t], withinPercentage(REL_PERCENT));
    }
  }

  @Test
  void without_contributions_the_dca_series_is_buy_and_hold() {
    EquityCurve equity = run("......", 0.0).equity();

    double[] expected = {1000, 1100, 1300, 1400, 1500, 1600};
    assertThat(equity.contributed()).hasSize(6).containsOnly(CAPITAL);
    assertThat(equity.strategy()).hasSize(6).containsOnly(CAPITAL);
    for (int t = 0; t < expected.length; t++) {
      assertThat(equity.dca().get(t)).isCloseTo(expected[t], withinPercentage(REL_PERCENT));
    }
  }

  static Stream<Arguments> lastPointCases() {
    return Stream.of(
        Arguments.of("base", BASE, "B.....", 1.0, 0.0),
        Arguments.of("monthly", MONTHLY, scriptWith(MONTHLY.size(), 29), 0.0, 1000.0),
        Arguments.of(
            "simulated",
            TestCandles.simulated(1, 504).getFirst(),
            scriptWith(504, 20, 200, 400),
            0.1,
            500.0));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("lastPointCases")
  void last_points_match_the_metrics(
      String name, List<Candle> candles, String script, double commission, double contribution) {
    BacktestResult result =
        engine.run(
            candles,
            ScriptedStrategy.of(script),
            ScriptedStrategy.PARAMETERS,
            new BacktestSettings(CAPITAL, commission, contribution));

    assertThat(result.equity().strategy().getLast()).isEqualTo(result.metrics().finalCapital());
    assertThat(result.equity().dca().getLast()).isEqualTo(result.metrics().dcaFinalCapital());
    assertThat(result.equity().contributed().getLast())
        .isEqualTo(result.metrics().contributedCapital());
  }

  @Test
  void last_strategy_point_is_net_of_the_forced_exit_commission() {
    BacktestResult result = run("B.....", 1.0);

    double shares = result.trades().getFirst().shares();
    double last = result.equity().strategy().getLast();
    assertThat(last).isCloseTo(shares * 16.0 * 0.99, withinPercentage(REL_PERCENT));
    assertThat(last).isLessThan(shares * 16.0);
  }

  @Test
  void contributed_series_is_the_running_sum_of_contributions() {
    BacktestResult result = runMonthly(monthlyScript(0), CAPITAL, 1000.0);

    List<Double> contributed = result.equity().contributed();
    for (int t = 0; t < MONTHLY.size(); t++) {
      LocalDate date = MONTHLY.get(t).date();
      double expected =
          sum(result.contributions().stream().filter(c -> !c.date().isAfter(date)).toList());
      assertThat(contributed.get(t)).isEqualTo(expected);
      if (t > 0) {
        assertThat(contributed.get(t)).isGreaterThanOrEqualTo(contributed.get(t - 1));
      }
    }
  }

  @Test
  void contributions_and_equity_are_deterministic() {
    String script = monthlyScript(0, 29);

    BacktestResult first = runMonthly(script, CAPITAL, 1000.0);
    BacktestResult second = runMonthly(script, CAPITAL, 1000.0);

    assertThat(second.contributions()).isEqualTo(first.contributions());
    assertThat(second.equity()).isEqualTo(first.equity());
  }

  private BacktestResult runOn(
      List<Candle> candles, String script, double capital, double commission, double monthly) {
    return engine.run(
        candles,
        ScriptedStrategy.of(script),
        ScriptedStrategy.PARAMETERS,
        new BacktestSettings(capital, commission, monthly));
  }

  // Con capital 1000, aportación 1000 y comisión 0 el DCA compra 200 acciones a 10 (2000, sesión 0)
  // y 125 a 8 (1000, sesión 30): dos compras, una por sesión con aportación.
  @Test
  void dca_makes_one_buy_per_contribution_session() {
    BacktestResult result = runMonthly(monthlyScript(0), CAPITAL, 1000.0);

    assertThat(result.metrics().dcaTradeCount()).isEqualTo(2);
    assertThat(result.metrics().dcaTradeCount()).isEqualTo(result.contributions().size());
  }

  @Test
  void dca_winners_are_buys_below_the_final_close() {
    BacktestMetrics metrics = monthlyMetrics(monthlyScript(0), CAPITAL, 1000.0);

    // Cierre final 9: el lote a 10 vale 200 x 9 = 1800 < 2000 y pierde; el de 8 vale
    // 125 x 9 = 1125 > 1000 y gana.
    assertThat(metrics.dcaWinningTrades()).isEqualTo(1);
    assertThat(metrics.dcaWinRate()).isCloseTo(0.5, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_buy_at_the_final_close_is_not_a_winner() {
    BacktestResult result =
        runOn(monthlyCandlesClosingAt(10.0), monthlyScript(0), CAPITAL, 0.0, 1000.0);

    // Cierre final 10: el lote a 10 vale 200 x 10 = 2000 = lo invertido (empate, no gana) y el
    // de 8 vale 125 x 10 = 1250 > 1000.
    assertThat(result.metrics().dcaWinningTrades()).isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource({"0.0, 1", "1.0, 0"})
  void dca_winner_is_net_of_commission(double commission, int winners) {
    BacktestResult result =
        runOn(monthlyCandlesClosingAt(8.1), monthlyScript(0), CAPITAL, commission, 1000.0);

    // Cierre final 8.1. Comisión 0: el lote a 8 gana (8 < 8.1) y el de 10 pierde. Comisión 1 %:
    // el lote a 8 cobra 8.1 x 0.99 = 8.019 y pagó 8 x 1.01 = 8.08, así que pierde; el de 10
    // también.
    assertThat(result.metrics().dcaWinningTrades()).isEqualTo(winners);
  }

  @Test
  void dca_drawdown_uses_its_time_weighted_index() {
    BacktestResult result = runMonthly(monthlyScript(0), CAPITAL, 1000.0);

    // Valor por participación 1000 (sesiones 0-29), 800 (30) y 900 (31): (1000 - 800) / 1000.
    // La equity del DCA (2000, 2600, 2925) nunca baja.
    assertThat(result.equity().dca()).isSorted();
    assertThat(result.metrics().dcaMaxDrawdown()).isCloseTo(0.2, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_without_contribution_is_buy_and_hold() {
    BacktestMetrics monthly = monthlyMetrics(monthlyScript(), CAPITAL, 0.0);

    // 100 acciones a 10: cierres 10 → 8 dan drawdown 0.2 y el cierre final 9 < 10 pierde.
    assertThat(monthly.dcaTradeCount()).isEqualTo(1);
    assertThat(monthly.dcaMaxDrawdown()).isCloseTo(0.2, withinPercentage(REL_PERCENT));
    assertThat(monthly.dcaWinningTrades()).isZero();

    // BASE: compra a 10, cierres crecientes (10, 11, 13, ..., 16): sin drawdown y gana (10 < 16).
    BacktestMetrics rising = run("......", 0.0).metrics();
    assertThat(rising.dcaTradeCount()).isEqualTo(1);
    assertThat(rising.dcaMaxDrawdown()).isZero();
    assertThat(rising.dcaWinningTrades()).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {"......", ".B....", ".B.S..", ".BSBS.", "B.....", "S.S.S."})
  void dca_without_contributions_makes_one_buy(String script) {
    assertThat(run(script, 0.1).metrics().dcaTradeCount()).isEqualTo(1);
  }

  @Test
  void dca_without_contributions_makes_one_buy_on_simulated_paths() {
    for (List<Candle> candles : TestCandles.simulated(3, 504)) {
      assertThat(
              run(candles, ScriptedStrategy.of(scriptWith(504, 20)), 0.1).metrics().dcaTradeCount())
          .isEqualTo(1);
    }
  }

  @Test
  void zero_initial_capital_dca_counts_only_the_monthly_buys() {
    BacktestMetrics metrics = monthlyMetrics(monthlyScript(0), 0.0, 500.0);

    // 50 acciones a 10 (500) y 62.5 a 8 (500). Cierre 9: 450 < 500 pierde, 562.5 > 500 gana.
    // Participación: 500 → 400 (sesión 30) → 450 (31): (500 - 400) / 500 = 0.2.
    assertThat(metrics.dcaTradeCount()).isEqualTo(2);
    assertThat(metrics.dcaWinningTrades()).isEqualTo(1);
    assertThat(metrics.dcaMaxDrawdown()).isCloseTo(0.2, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_profit_is_final_value_minus_contributed() {
    // 325 acciones x 9 = 2925 menos 3000 aportados.
    assertThat(monthlyMetrics(monthlyScript(0), CAPITAL, 1000.0).dcaProfit())
        .isCloseTo(-75.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_metrics_are_consistent_on_simulated_paths() {
    for (List<Candle> candles : TestCandles.simulated(3, 504)) {
      BacktestResult result = runOn(candles, scriptWith(504, 20), CAPITAL, 0.1, 500.0);
      BacktestMetrics metrics = result.metrics();

      assertThat(metrics.dcaTradeCount()).isEqualTo(result.contributions().size());
      assertThat(metrics.dcaWinningTrades()).isBetween(0, metrics.dcaTradeCount());
      assertThat(metrics.dcaMaxDrawdown()).isGreaterThanOrEqualTo(0.0).isLessThan(1.0);
      assertThat(metrics.dcaWinRate()).isBetween(0.0, 1.0);
    }
  }

  @Test
  void metrics_with_contributions_are_deterministic() {
    String script = monthlyScript(0, 29);

    assertThat(runMonthly(script, CAPITAL, 1000.0)).isEqualTo(runMonthly(script, CAPITAL, 1000.0));
    assertThat(monthlyMetrics(script, 0.0, 500.0)).isEqualTo(monthlyMetrics(script, 0.0, 500.0));
  }

  private BacktestResult runAtClose(String script, double commissionPercent) {
    return run(BASE, ScriptedStrategy.atClose(script), commissionPercent);
  }

  private BacktestResult run(
      List<Candle> candles, ScriptedStrategy strategy, BacktestSettings settings) {
    return engine.run(candles, strategy, ScriptedStrategy.PARAMETERS, settings);
  }

  private BacktestResult runMonthlyAtClose(String script) {
    return run(
        MONTHLY, ScriptedStrategy.atClose(script), new BacktestSettings(CAPITAL, 0.0, 100.0));
  }

  @Test
  void same_close_signals_execute_at_their_own_close() {
    BacktestResult result = runAtClose(".B..S.", 0.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.entryDate()).isEqualTo(BASE.get(1).date());
    assertThat(trade.entryPrice()).isEqualTo(11.0);
    assertThat(trade.exitDate()).isEqualTo(BASE.get(4).date());
    assertThat(trade.exitPrice()).isEqualTo(15.0);
    assertThat(trade.closedAtEnd()).isFalse();
    assertThat(result.metrics().finalCapital())
        .isCloseTo(CAPITAL * 15.0 / 11.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void same_close_execution_charges_commission_on_both_sides() {
    BacktestResult result = runAtClose(".B..S.", 1.0);

    assertThat(result.metrics().finalCapital())
        .isCloseTo(CAPITAL * (15.0 * 0.99) / (11.0 * 1.01), withinPercentage(REL_PERCENT));
  }

  @Test
  void same_close_equity_starts_moving_after_the_buy_close() {
    List<Double> equity = runAtClose(".B..S.", 0.0).equity().strategy();

    double[] expected = {1000, 1000, 13000.0 / 11, 14000.0 / 11, 15000.0 / 11, 15000.0 / 11};
    assertThat(equity).hasSize(expected.length);
    for (int t = 0; t < expected.length; t++) {
      assertThat(equity.get(t)).isCloseTo(expected[t], withinPercentage(REL_PERCENT));
    }
  }

  @Test
  void same_close_buy_on_the_first_session_executes() {
    Trade trade = runAtClose("B...S.", 0.0).trades().getFirst();

    assertThat(trade.entryDate()).isEqualTo(BASE.get(0).date());
    assertThat(trade.entryPrice()).isEqualTo(10.0);
    assertThat(trade.exitDate()).isEqualTo(BASE.get(4).date());
    assertThat(trade.exitPrice()).isEqualTo(15.0);
  }

  @ParameterizedTest
  @CsvSource({"B....S, false", "B....., true"})
  void same_close_sell_on_the_last_session_is_not_a_forced_close(
      String script, boolean closedAtEnd) {
    BacktestResult result = runAtClose(script, 0.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.exitDate()).isEqualTo(BASE.get(5).date());
    assertThat(trade.exitPrice()).isEqualTo(16.0);
    assertThat(trade.closedAtEnd()).isEqualTo(closedAtEnd);
    assertThat(result.metrics().finalCapital()).isCloseTo(1600.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void same_close_buy_invests_the_contribution_of_that_session() {
    BacktestResult result = runMonthlyAtClose(monthlyScript(30));

    // (1000 + 100 + 100) / 8 = 150 participaciones, liquidadas a 9.
    assertThat(result.trades()).hasSize(1);
    assertThat(result.trades().getFirst().shares()).isCloseTo(150.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().finalCapital()).isCloseTo(1350.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().uninvestedCash()).isZero();
  }

  @Test
  void same_close_contribution_waits_in_cash_while_invested() {
    BacktestResult result = runMonthlyAtClose(monthlyScript(0));

    // 1100 / 10 = 110 participaciones; el abono de la sesión 30 queda en efectivo.
    assertThat(result.trades()).hasSize(1);
    assertThat(result.metrics().uninvestedCash()).isCloseTo(100.0, withinPercentage(REL_PERCENT));
    assertThat(result.metrics().finalCapital()).isCloseTo(1090.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_does_not_depend_on_the_execution_mode() {
    BacktestSettings settings = new BacktestSettings(CAPITAL, 0.1, 100.0);
    String script = monthlyScript(0, 29);

    BacktestResult nextOpen = run(MONTHLY, ScriptedStrategy.of(script), settings);
    BacktestResult sameClose = run(MONTHLY, ScriptedStrategy.atClose(script), settings);

    // Sin esta comprobación el test pasaría aunque el modo se ignorase.
    assertThat(sameClose.trades()).isNotEqualTo(nextOpen.trades());
    assertThat(sameClose.metrics().dcaFinalCapital())
        .isEqualTo(nextOpen.metrics().dcaFinalCapital());
    assertThat(sameClose.metrics().dcaMaxDrawdown()).isEqualTo(nextOpen.metrics().dcaMaxDrawdown());
    assertThat(sameClose.metrics().dcaTradeCount()).isEqualTo(nextOpen.metrics().dcaTradeCount());
    assertThat(sameClose.metrics().dcaWinningTrades())
        .isEqualTo(nextOpen.metrics().dcaWinningTrades());
    assertThat(sameClose.equity().dca()).isEqualTo(nextOpen.equity().dca());
    assertThat(sameClose.equity().contributed()).isEqualTo(nextOpen.equity().contributed());
    assertThat(sameClose.contributions()).isEqualTo(nextOpen.contributions());
  }

  @Test
  void same_close_execution_is_deterministic() {
    BacktestResult first = runAtClose(".B..S.", 1.0);
    BacktestResult second = runAtClose(".B..S.", 1.0);

    assertThat(first.trades()).isNotEmpty();
    assertThat(second).isEqualTo(first);
  }
}
