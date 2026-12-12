package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.Signal;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
    double[][] openClose = new double[32][];
    Arrays.fill(openClose, new double[] {10, 10});
    openClose[30] = new double[] {8, 8};
    openClose[31] = new double[] {8, 9};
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
  void buy_with_an_open_position_tops_it_up() {
    BacktestResult result = runMonthly(monthlyScript(0, 29), CAPITAL, 1000.0);

    assertThat(result.trades()).hasSize(1);
    Trade trade = result.trades().getFirst();
    assertThat(trade.entryDate()).isEqualTo(MONTHLY.get(1).date());
    assertThat(trade.shares()).isCloseTo(325.0, withinPercentage(REL_PERCENT));
    assertThat(trade.entryCapital()).isCloseTo(3000.0, withinPercentage(REL_PERCENT));
    assertThat(trade.entryPrice()).isCloseTo(3000.0 / 325.0, withinPercentage(REL_PERCENT));
    assertThat(trade.exitCapital()).isCloseTo(2925.0, withinPercentage(REL_PERCENT));
    assertThat(trade.closedAtEnd()).isTrue();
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

  @Test
  void metrics_with_contributions_are_deterministic() {
    String script = monthlyScript(0, 29);

    assertThat(runMonthly(script, CAPITAL, 1000.0)).isEqualTo(runMonthly(script, CAPITAL, 1000.0));
    assertThat(monthlyMetrics(script, 0.0, 500.0)).isEqualTo(monthlyMetrics(script, 0.0, 500.0));
  }
}
