package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BacktestSettingsTest {

  // 1e-9 relativo (feature #1) = 1e-7 %.
  private static final double REL_PERCENT = 1e-7;

  private static final BacktestSettings CONTRIBUTING = new BacktestSettings(1000.0, 0.0, 100.0);

  @ParameterizedTest
  @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_non_positive_or_non_finite_capital(double capital) {
    assertThatThrownBy(() -> new BacktestSettings(capital, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, 5.01, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_commission_outside_0_to_5_percent(double commissionPercent) {
    assertThatThrownBy(() -> new BacktestSettings(1000.0, commissionPercent))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @CsvSource({"0.0, 0.0", "1.0, 0.01", "5.0, 0.05"})
  void accepts_commission_bounds_and_exposes_rate(double commissionPercent, double rate) {
    BacktestSettings settings = new BacktestSettings(1000.0, commissionPercent);

    assertThat(settings.initialCapital()).isEqualTo(1000.0);
    assertThat(settings.commissionPercent()).isEqualTo(commissionPercent);
    assertThat(settings.commissionRate()).isCloseTo(rate, withinPercentage(REL_PERCENT));
  }

  @Test
  void buys_with_commission_on_traded_notional() {
    assertThat(new BacktestSettings(1000.0, 0.0).sharesBought(1000.0, 12.0))
        .isCloseTo(1000.0 / 12.0, withinPercentage(REL_PERCENT));
    // Importe negociado (82.508... x 12 = 990.099) + 1 % de comisión (9.901) = 1000.
    assertThat(new BacktestSettings(1000.0, 1.0).sharesBought(1000.0, 12.0))
        .isCloseTo(82.50825082508251, withinPercentage(REL_PERCENT));
  }

  @Test
  void accepts_zero_capital_with_a_positive_contribution() {
    BacktestSettings settings = new BacktestSettings(0.0, 0.0, 100.0);

    assertThat(settings.initialCapital()).isEqualTo(0.0);
    assertThat(settings.monthlyContribution()).isEqualTo(100.0);
  }

  @Test
  void rejects_zero_capital_and_zero_contribution() {
    assertThatThrownBy(() -> new BacktestSettings(0.0, 0.0, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1.0, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_negative_or_non_finite_capital_even_with_contribution(double capital) {
    assertThatThrownBy(() -> new BacktestSettings(capital, 0.0, 100.0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_negative_or_non_finite_contribution(double contribution) {
    assertThatThrownBy(() -> new BacktestSettings(1000.0, 0.0, contribution))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void two_argument_constructor_means_no_contribution() {
    assertThat(new BacktestSettings(1000.0, 0.1)).isEqualTo(new BacktestSettings(1000.0, 0.1, 0.0));
  }

  @Test
  void credits_the_first_session_of_the_series() {
    assertThat(CONTRIBUTING.contributionOn(TestCandles.flat(40, 10.0), 0)).isEqualTo(100.0);
  }

  @Test
  void credits_the_first_session_of_each_calendar_month() {
    List<Candle> candles = TestCandles.flat(40, 10.0);

    assertThat(CONTRIBUTING.contributionOn(candles, 0)).isEqualTo(100.0);
    assertThat(CONTRIBUTING.contributionOn(candles, 29)).isEqualTo(0.0);
    assertThat(CONTRIBUTING.contributionOn(candles, 30)).isEqualTo(100.0);
    assertThat(CONTRIBUTING.contributionOn(candles, 31)).isEqualTo(0.0);
    assertThat(credits(CONTRIBUTING, candles)).containsOnly(0.0, 100.0).hasSize(40);
    assertThat(credits(CONTRIBUTING, candles).stream().mapToDouble(Double::doubleValue).sum())
        .isEqualTo(200.0);
  }

  @Test
  void credits_the_first_trading_day_after_a_gap() {
    List<Candle> candles =
        TestCandles.onDates(
            10.0,
            LocalDate.of(2026, 1, 29),
            LocalDate.of(2026, 1, 30),
            LocalDate.of(2026, 2, 2),
            LocalDate.of(2026, 2, 3));

    assertThat(credits(CONTRIBUTING, candles)).containsExactly(100.0, 0.0, 100.0, 0.0);
  }

  @Test
  void compares_year_and_month_not_only_the_month() {
    List<Candle> candles =
        TestCandles.onDates(
            10.0, LocalDate.of(2026, 3, 31), LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 2));

    assertThat(credits(CONTRIBUTING, candles)).containsExactly(100.0, 100.0, 0.0);
  }

  @Test
  void credits_across_the_year_boundary_once() {
    List<Candle> candles =
        TestCandles.onDates(
            10.0, LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 2));

    assertThat(credits(CONTRIBUTING, candles)).containsExactly(100.0, 100.0, 0.0);
  }

  @Test
  void credits_nothing_for_months_without_sessions() {
    List<Candle> candles =
        TestCandles.onDates(
            10.0, LocalDate.of(2026, 1, 30), LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 3));

    assertThat(credits(CONTRIBUTING, candles)).containsExactly(100.0, 100.0, 0.0);
  }

  @Test
  void zero_contribution_credits_nothing() {
    BacktestSettings settings = new BacktestSettings(1000.0, 0.0, 0.0);

    assertThat(credits(settings, TestCandles.flat(40, 10.0))).containsOnly(0.0).hasSize(40);
  }

  @Test
  void rejects_a_session_outside_the_series() {
    List<Candle> candles = TestCandles.flat(40, 10.0);

    assertThatThrownBy(() -> CONTRIBUTING.contributionOn(candles, -1))
        .isInstanceOf(IndexOutOfBoundsException.class);
    assertThatThrownBy(() -> CONTRIBUTING.contributionOn(candles, candles.size()))
        .isInstanceOf(IndexOutOfBoundsException.class);
  }

  private static List<Double> credits(BacktestSettings settings, List<Candle> candles) {
    return IntStream.range(0, candles.size())
        .mapToObj(session -> settings.contributionOn(candles, session))
        .toList();
  }

  @Test
  void sells_with_commission_on_traded_notional() {
    // 82.508... x 15 = 1237.62 negociado; menos 1 % = 14850 / 12.12.
    assertThat(new BacktestSettings(1000.0, 1.0).proceeds(82.50825082508251, 15.0))
        .isCloseTo(1225.2475247524753, withinPercentage(REL_PERCENT));
    assertThat(new BacktestSettings(1000.0, 0.0).proceeds(82.50825082508251, 15.0))
        .isCloseTo(82.50825082508251 * 15.0, withinPercentage(REL_PERCENT));
  }
}
