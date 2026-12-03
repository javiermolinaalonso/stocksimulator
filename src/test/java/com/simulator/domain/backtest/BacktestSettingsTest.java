package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BacktestSettingsTest {

  // 1e-9 relativo (feature #1) = 1e-7 %.
  private static final double REL_PERCENT = 1e-7;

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
  void sells_with_commission_on_traded_notional() {
    // 82.508... x 15 = 1237.62 negociado; menos 1 % = 14850 / 12.12.
    assertThat(new BacktestSettings(1000.0, 1.0).proceeds(82.50825082508251, 15.0))
        .isCloseTo(1225.2475247524753, withinPercentage(REL_PERCENT));
    assertThat(new BacktestSettings(1000.0, 0.0).proceeds(82.50825082508251, 15.0))
        .isCloseTo(82.50825082508251 * 15.0, withinPercentage(REL_PERCENT));
  }
}
