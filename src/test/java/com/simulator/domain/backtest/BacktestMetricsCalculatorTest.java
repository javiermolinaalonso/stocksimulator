package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

  private static BacktestMetrics noTradesOn(List<Double> equity, double capital) {
    return BacktestMetricsCalculator.calculate(
        flatCandles(equity.size()), List.of(), equity, new BacktestSettings(capital, 0.0));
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

  @ParameterizedTest
  @CsvSource({
    // c = 0: 110 / 100 - 1.
    "0.0, 0.1",
    // c = 1 %: acciones = C / (100 x 1.01); venta = acciones x 110 x 0.99.
    "1.0, 0.0782178217821782"
  })
  void buy_and_hold_buys_first_open_sells_last_close(double commissionPercent, double expected) {
    BacktestMetrics metrics =
        BacktestMetricsCalculator.calculate(
            THREE_CANDLES,
            List.of(),
            List.of(1000.0, 1000.0, 1000.0),
            new BacktestSettings(1000.0, commissionPercent));

    assertThat(metrics.buyAndHoldReturn()).isCloseTo(expected, withinPercentage(REL_PERCENT));
  }

  @Test
  void excess_return_is_in_percentage_points() {
    BacktestMetrics metrics = new BacktestMetrics(1000.0, 1250.0, 0.25, 0.6, 0, 0, 0.0);

    assertThat(metrics.excessReturnPoints()).isCloseTo(-35.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void win_rate_counts_strictly_positive_trades() {
    BacktestMetrics metrics =
        BacktestMetricsCalculator.calculate(
            THREE_CANDLES,
            List.of(tradeWithProfit(5.0), tradeWithProfit(-3.0), tradeWithProfit(0.0)),
            List.of(1000.0, 1005.0, 1002.0),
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
        BacktestMetricsCalculator.calculate(candles, trades, equity, settings);

    // 95040 x 98.01 / (101 x 82.82 x 1000) - 1
    double totalReturn = 0.11357690900700779;
    // 99 x 0.99 / (100 x 1.01) - 1
    double buyAndHold = -2.99 / 101.0;
    assertThat(metrics.initialCapital()).isEqualTo(1000.0);
    assertThat(metrics.finalCapital()).isCloseTo(1113.5769090070078, withinPercentage(REL_PERCENT));
    assertThat(metrics.totalReturn()).isCloseTo(totalReturn, withinPercentage(REL_PERCENT));
    assertThat(metrics.buyAndHoldReturn()).isCloseTo(buyAndHold, withinPercentage(REL_PERCENT));
    assertThat(metrics.excessReturnPoints())
        .isCloseTo(14.318086940304731, withinPercentage(REL_PERCENT));
    assertThat(metrics.tradeCount()).isEqualTo(2);
    assertThat(metrics.winningTrades()).isEqualTo(1);
    assertThat(metrics.winRate().getAsDouble()).isCloseTo(0.5, withinPercentage(REL_PERCENT));
    // Pico 1000 (día 1) a valle 90000/101 (día 2) = 11/101.
    assertThat(metrics.maxDrawdown()).isCloseTo(11.0 / 101.0, withinPercentage(REL_PERCENT));
  }

  @Test
  void rejects_equity_curve_with_different_length_than_candles() {
    assertThatThrownBy(() ->
            BacktestMetricsCalculator.calculate(
                THREE_CANDLES,
                List.of(),
                List.of(1000.0, 1000.0),
                new BacktestSettings(1000.0, 0.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_empty_candles() {
    assertThatThrownBy(() ->
            BacktestMetricsCalculator.calculate(
                List.of(), List.of(), List.of(), new BacktestSettings(1000.0, 0.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
