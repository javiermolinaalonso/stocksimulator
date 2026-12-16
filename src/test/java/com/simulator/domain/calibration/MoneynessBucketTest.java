package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MoneynessBucketTest {

  private static final double SPOT = 100.0;

  @ParameterizedTest
  @CsvSource({
    "100.0, AT_THE_MONEY",
    "97.6, AT_THE_MONEY",
    "102.5, AT_THE_MONEY",
    "97.5, PUT_WING",
    "102.6, CALL_WING"
  })
  void classifies_strike_by_log_moneyness(double strike, MoneynessBucket expected) {
    assertThat(MoneynessBucket.of(SPOT, strike)).isEqualTo(expected);
  }

  @Test
  void band_edge_is_at_the_money() {
    assertThat(MoneynessBucket.ATM_LOG_MONEYNESS).isEqualTo(0.025);
    assertThat(MoneynessBucket.of(SPOT, SPOT * Math.exp(0.025)))
        .isEqualTo(MoneynessBucket.AT_THE_MONEY);
    assertThat(MoneynessBucket.of(SPOT, SPOT * Math.exp(-0.025)))
        .isEqualTo(MoneynessBucket.AT_THE_MONEY);
  }

  @ParameterizedTest
  @CsvSource({
    "0, 100",
    "-1, 100",
    "NaN, 100",
    "Infinity, 100",
    "100, 0",
    "100, -1",
    "100, NaN",
    "100, Infinity"
  })
  void rejects_invalid_prices(double spot, double strike) {
    assertThatThrownBy(() -> MoneynessBucket.of(spot, strike))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void labels_in_spanish() {
    assertThat(MoneynessBucket.values())
        .extracting(MoneynessBucket::label)
        .containsExactly("puts OTM", "ATM", "calls OTM");
  }

  @Test
  void declaration_order_is_the_report_order() {
    assertThat(MoneynessBucket.values())
        .containsExactly(
            MoneynessBucket.PUT_WING, MoneynessBucket.AT_THE_MONEY, MoneynessBucket.CALL_WING);
  }
}
