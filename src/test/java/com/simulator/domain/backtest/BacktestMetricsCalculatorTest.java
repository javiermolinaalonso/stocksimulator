package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class BacktestMetricsCalculatorTest {

  // 1e-9 relativo (feature #1) = 1e-7 %.
  private static final double REL_PERCENT = 1e-7;

  private static final List<Candle> THREE_CANDLES =
      TestCandles.of(new double[][] {{100, 101}, {102, 105}, {104, 110}});

  private static List<Candle> flatCandles(int n) {
    double[][] openClose = new double[n][];
    for (int i = 0; i < n; i++) {
      openClose[i] = new double[] {100, 100};
    }
    return TestCandles.of(openClose);
  }

  private static Trade tradeWithProfit(double profit) {
    LocalDate day = THREE_CANDLES.get(0).date();
    return new Trade(day, 100.0, day.plusDays(1), 100.0, 10.0, 1000.0, 1000.0 + profit, false);
  }

  // Sin aportaciones el valor de la participación es la equity y el aportado el capital inicial.
  private static AccountHistory withoutContributions(List<Double> unitValues, double capital) {
    return new AccountHistory(unitValues, unitValues.getLast(), capital, 0.0);
  }

  // Los casos que no miran el DCA le dan una historia plana con el capital final indicado.
  private static BacktestMetrics withFlatDca(
      List<Candle> candles,
      List<Trade> trades,
      AccountHistory strategy,
      double dcaFinalCapital,
      BacktestSettings settings) {
    AccountHistory dca =
        new AccountHistory(
            Collections.nCopies(candles.size(), 100.0), dcaFinalCapital, dcaFinalCapital, 0.0);
    return BacktestMetricsCalculator.calculate(candles, trades, strategy, List.of(), dca, settings);
  }

  private static BacktestMetrics noTradesOn(List<Double> equity, double capital) {
    return withFlatDca(
        flatCandles(equity.size()),
        List.of(),
        withoutContributions(equity, capital),
        capital,
        new BacktestSettings(capital, 0.0));
  }

  @Test
  void return_is_relative_to_contributed_capital() {
    BacktestMetrics metrics =
        withFlatDca(
            flatCandles(3),
            List.of(),
            new AccountHistory(List.of(100.0, 100.0, 100.0), 1500.0, 1200.0, 0.0),
            1200.0,
            new BacktestSettings(1000.0, 0.0, 100.0));

    assertThat(metrics.contributedCapital()).isEqualTo(1200.0);
    assertThat(metrics.finalCapital()).isEqualTo(1500.0);
    assertThat(metrics.totalReturn()).isCloseTo(0.25, withinPercentage(REL_PERCENT));
  }

  @Test
  void drawdown_is_computed_on_unit_values() {
    // La equity final (5000) nunca cae: solo el índice por participación registra la caída.
    BacktestMetrics metrics =
        withFlatDca(
            flatCandles(4),
            List.of(),
            new AccountHistory(List.of(100.0, 120.0, 90.0, 130.0), 5000.0, 4000.0, 0.0),
            4000.0,
            new BacktestSettings(1000.0, 0.0, 100.0));

    assertThat(metrics.maxDrawdown()).isCloseTo(0.25, withinPercentage(REL_PERCENT));
  }

  @Test
  void passes_uninvested_cash_through() {
    BacktestMetrics metrics =
        withFlatDca(
            flatCandles(2),
            List.of(),
            new AccountHistory(List.of(100.0, 100.0), 1000.0, 1000.0, 400.0),
            1000.0,
            new BacktestSettings(1000.0, 0.0));

    assertThat(metrics.uninvestedCash()).isEqualTo(400.0);
    assertThat(metrics.dcaFinalCapital()).isEqualTo(1000.0);
  }

  @Test
  void derives_profit_and_dca_comparison() {
    BacktestMetrics metrics =
        new BacktestMetrics(1000.0, 1250.0, 0.25, 0, 0, 0.0, 1000.0, 0.0, 1100.0, 0.0, 4, 3);

    assertThat(metrics.profit()).isCloseTo(250.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaReturn()).isCloseTo(0.1, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaDifference()).isCloseTo(150.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void rejects_non_positive_contributed_capital() {
    assertThatThrownBy(() ->
            withFlatDca(
                THREE_CANDLES,
                List.of(),
                new AccountHistory(List.of(1.0, 1.0, 1.0), 0.0, 0.0, 0.0),
                0.0,
                new BacktestSettings(1000.0, 0.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void max_drawdown_is_largest_peak_to_trough_drop() {
    BacktestMetrics metrics = noTradesOn(List.of(100.0, 120.0, 90.0, 110.0, 80.0, 130.0), 100.0);

    // (120 - 80) / 120: el pico 120 se mantiene tras el rebote a 110.
    assertThat(metrics.maxDrawdown()).isCloseTo(1.0 / 3.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void max_drawdown_is_zero_for_non_decreasing_equity() {
    assertThat(noTradesOn(List.of(100.0, 100.0, 110.0), 100.0).maxDrawdown()).isZero();
  }

  @Test
  void total_return_uses_last_equity() {
    BacktestMetrics metrics = noTradesOn(List.of(1000.0, 900.0, 1250.0), 1000.0);

    assertThat(metrics.initialCapital()).isEqualTo(1000.0);
    assertThat(metrics.finalCapital()).isEqualTo(1250.0);
    assertThat(metrics.totalReturn()).isCloseTo(0.25, withinPercentage(REL_PERCENT));
  }

  @Test
  void win_rate_counts_strictly_positive_trades() {
    BacktestMetrics metrics =
        withFlatDca(
            THREE_CANDLES,
            List.of(tradeWithProfit(5.0), tradeWithProfit(-3.0), tradeWithProfit(0.0)),
            withoutContributions(List.of(1000.0, 1005.0, 1002.0), 1000.0),
            1000.0,
            new BacktestSettings(1000.0, 0.0));

    assertThat(metrics.tradeCount()).isEqualTo(3);
    assertThat(metrics.winningTrades()).isEqualTo(1);
    assertThat(metrics.winRate()).isPresent();
    assertThat(metrics.winRate().getAsDouble()).isCloseTo(1.0 / 3.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void no_trades_gives_empty_win_rate_and_zero_return() {
    BacktestMetrics metrics = noTradesOn(List.of(1000.0, 1000.0, 1000.0), 1000.0);

    assertThat(metrics.tradeCount()).isZero();
    assertThat(metrics.winningTrades()).isZero();
    assertThat(metrics.winRate()).isEmpty();
    assertThat(metrics.finalCapital()).isEqualTo(1000.0);
    assertThat(metrics.totalReturn()).isZero();
    assertThat(metrics.maxDrawdown()).isZero();
  }

  @Test
  void hand_built_series_with_commission_yields_all_metrics() {
    // Velas (open, close); c = 1 %; capital 1000.
    // Op. 1: compra a la apertura del día 2 (100), vende a la apertura del día 4 (96).
    // Op. 2: compra a la apertura del día 5 (82), cerrada al final al cierre del día 5 (99).
    List<Candle> candles =
        TestCandles.of(new double[][] {{100, 100}, {100, 90}, {90, 95}, {96, 80}, {82, 99}});
    BacktestSettings settings = new BacktestSettings(1000.0, 1.0);

    double shares1 = 1000.0 / 101.0; // 1000 / (100 x 1.01)
    double cashAfter1 = 95040.0 / 101.0; // shares1 x 96 x 0.99
    double shares2 = cashAfter1 / 82.82; // cashAfter1 / (82 x 1.01)
    double cashAfter2 = 95040.0 / 101.0 * 98.01 / 82.82; // shares2 x 99 x 0.99

    // La compra también paga comisión sobre el importe negociado (CA-9).
    assertThat(settings.sharesBought(1000.0, 100.0))
        .isCloseTo(shares1, withinPercentage(REL_PERCENT));
    assertThat(settings.proceeds(shares1, 96.0))
        .isCloseTo(cashAfter1, withinPercentage(REL_PERCENT));
    assertThat(settings.sharesBought(cashAfter1, 82.0))
        .isCloseTo(shares2, withinPercentage(REL_PERCENT));
    assertThat(settings.proceeds(shares2, 99.0))
        .isCloseTo(cashAfter2, withinPercentage(REL_PERCENT));

    List<Trade> trades =
        List.of(
            new Trade(
                candles.get(1).date(),
                100.0,
                candles.get(3).date(),
                96.0,
                shares1,
                1000.0,
                cashAfter1,
                false),
            new Trade(
                candles.get(4).date(),
                82.0,
                candles.get(4).date(),
                99.0,
                shares2,
                cashAfter1,
                cashAfter2,
                true));
    // Capital al cierre de cada día: efectivo, o acciones x cierre si hay posición.
    List<Double> equity = List.of(1000.0, 90000.0 / 101.0, 95000.0 / 101.0, cashAfter1, cashAfter2);

    BacktestMetrics metrics =
        withFlatDca(
            candles,
            trades,
            withoutContributions(equity, 1000.0),
            settings.proceeds(settings.sharesBought(1000.0, 100.0), 99.0),
            settings);

    // 95040 x 98.01 / (101 x 82.82 x 1000) - 1
    double totalReturn = 0.11357690900700779;
    // 99 x 0.99 / (100 x 1.01) - 1
    double dcaReturn = -2.99 / 101.0;
    assertThat(metrics.initialCapital()).isEqualTo(1000.0);
    assertThat(metrics.finalCapital()).isCloseTo(1113.5769090070078, withinPercentage(REL_PERCENT));
    assertThat(metrics.totalReturn()).isCloseTo(totalReturn, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaReturn()).isCloseTo(dcaReturn, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaDifference()).isCloseTo(143.1808694030473, withinPercentage(REL_PERCENT));
    assertThat(metrics.tradeCount()).isEqualTo(2);
    assertThat(metrics.winningTrades()).isEqualTo(1);
    assertThat(metrics.winRate().getAsDouble()).isCloseTo(0.5, withinPercentage(REL_PERCENT));
    // Pico 1000 (día 1) a valle 90000/101 (día 2) = 11/101.
    assertThat(metrics.maxDrawdown()).isCloseTo(11.0 / 101.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void rejects_unit_values_with_a_different_length() {
    assertThatThrownBy(() ->
            withFlatDca(
                THREE_CANDLES,
                List.of(),
                withoutContributions(List.of(1000.0, 1000.0), 1000.0),
                1000.0,
                new BacktestSettings(1000.0, 0.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void dca_drawdown_uses_the_same_definition_as_the_strategy() {
    List<Double> unitValues = List.of(100.0, 120.0, 90.0, 110.0, 80.0, 130.0);
    AccountHistory history = withoutContributions(unitValues, 100.0);

    BacktestMetrics metrics =
        BacktestMetricsCalculator.calculate(
            flatCandles(6),
            List.of(),
            history,
            List.of(),
            history,
            new BacktestSettings(100.0, 0.0));

    assertThat(metrics.dcaMaxDrawdown()).isEqualTo(metrics.maxDrawdown());
    // (120 - 80) / 120: el pico 120 se mantiene tras el rebote a 110.
    assertThat(metrics.dcaMaxDrawdown()).isCloseTo(1.0 / 3.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_drawdown_is_computed_on_dca_unit_values() {
    // La estrategia no cae nunca; el DCA baja de 120 a 90: (120 - 90) / 120 = 0.25.
    BacktestMetrics metrics =
        BacktestMetricsCalculator.calculate(
            flatCandles(4),
            List.of(),
            new AccountHistory(List.of(100.0, 100.0, 100.0, 100.0), 5000.0, 4000.0, 0.0),
            List.of(),
            new AccountHistory(List.of(100.0, 120.0, 90.0, 130.0), 5000.0, 4000.0, 0.0),
            new BacktestSettings(1000.0, 0.0, 100.0));

    assertThat(metrics.maxDrawdown()).isZero();
    assertThat(metrics.dcaMaxDrawdown()).isCloseTo(0.25, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_counts_purchases_and_winners_like_trades() {
    BacktestMetrics metrics =
        BacktestMetricsCalculator.calculate(
            THREE_CANDLES,
            List.of(),
            withoutContributions(List.of(1000.0, 1000.0, 1000.0), 1000.0),
            List.of(tradeWithProfit(5.0), tradeWithProfit(-3.0), tradeWithProfit(0.0)),
            new AccountHistory(List.of(100.0, 100.0, 100.0), 1000.0, 1000.0, 0.0),
            new BacktestSettings(1000.0, 0.0));

    // Solo +5 gana: el beneficio 0 no cuenta, igual que en la estrategia.
    assertThat(metrics.dcaTradeCount()).isEqualTo(3);
    assertThat(metrics.dcaWinningTrades()).isEqualTo(1);
    assertThat(metrics.dcaWinRate()).isCloseTo(1.0 / 3.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void dca_final_capital_comes_from_the_dca_history() {
    BacktestMetrics metrics =
        BacktestMetricsCalculator.calculate(
            THREE_CANDLES,
            List.of(),
            withoutContributions(List.of(1000.0, 1000.0, 1000.0), 1000.0),
            List.of(),
            new AccountHistory(List.of(100.0, 100.0, 100.0), 1234.5, 1000.0, 0.0),
            new BacktestSettings(1000.0, 0.0));

    assertThat(metrics.dcaFinalCapital()).isEqualTo(1234.5);
  }

  @Test
  void rejects_dca_unit_values_with_a_different_length() {
    assertThatThrownBy(() ->
            BacktestMetricsCalculator.calculate(
                THREE_CANDLES,
                List.of(),
                withoutContributions(List.of(1000.0, 1000.0, 1000.0), 1000.0),
                List.of(),
                new AccountHistory(List.of(100.0, 100.0), 1000.0, 1000.0, 0.0),
                new BacktestSettings(1000.0, 0.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void derives_dca_profit_and_win_rate() {
    BacktestMetrics metrics =
        new BacktestMetrics(1000.0, 1250.0, 0.25, 0, 0, 0.0, 1000.0, 0.0, 1100.0, 0.0, 4, 3);

    // 1100 - 1000 y 3 / 4.
    assertThat(metrics.dcaProfit()).isCloseTo(100.0, withinPercentage(REL_PERCENT));
    assertThat(metrics.dcaWinRate()).isCloseTo(0.75, withinPercentage(REL_PERCENT));
  }

  @Test
  void rejects_empty_candles() {
    assertThatThrownBy(() ->
            withFlatDca(
                List.of(),
                List.of(),
                new AccountHistory(List.of(), 1000.0, 1000.0, 0.0),
                1000.0,
                new BacktestSettings(1000.0, 0.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
