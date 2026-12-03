package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class TradeTest {

  private static final double REL_PERCENT = 1e-7;
  private static final LocalDate ENTRY = TestSimulations.START;
  private static final LocalDate EXIT = ENTRY.plusDays(3);

  private static Trade trade(double entryCapital, double exitCapital) {
    return new Trade(ENTRY, 100.0, EXIT, 125.0, 10.0, entryCapital, exitCapital, false);
  }

  @Test
  void profit_and_return_come_from_capital_before_and_after() {
    Trade trade = trade(1000.0, 1250.0);

    assertThat(trade.profit()).isCloseTo(250.0, withinPercentage(REL_PERCENT));
    assertThat(trade.returnRate()).isCloseTo(0.25, withinPercentage(REL_PERCENT));
    assertThat(trade.isWinner()).isTrue();
  }

  @Test
  void losing_trade_has_negative_profit_and_return() {
    Trade trade = trade(1000.0, 900.0);

    assertThat(trade.profit()).isCloseTo(-100.0, withinPercentage(REL_PERCENT));
    assertThat(trade.returnRate()).isCloseTo(-0.1, withinPercentage(REL_PERCENT));
    assertThat(trade.isWinner()).isFalse();
  }

  @Test
  void break_even_trade_is_not_a_winner() {
    Trade trade = trade(1000.0, 1000.0);

    assertThat(trade.profit()).isZero();
    assertThat(trade.isWinner()).isFalse();
  }

  @Test
  void accepts_same_day_exit_closed_at_end() {
    // Compra a la apertura de la última vela y cierre forzoso a su cierre (CA-8).
    Trade trade = new Trade(ENTRY, 100.0, ENTRY, 101.0, 10.0, 1000.0, 1010.0, true);

    assertThat(trade.entryDate()).isEqualTo(trade.exitDate());
    assertThat(trade.closedAtEnd()).isTrue();
    assertThat(trade.entryPrice()).isEqualTo(100.0);
    assertThat(trade.exitPrice()).isEqualTo(101.0);
    assertThat(trade.shares()).isEqualTo(10.0);
    assertThat(trade.entryCapital()).isEqualTo(1000.0);
    assertThat(trade.exitCapital()).isEqualTo(1010.0);
  }

  static Stream<Arguments> invalidTrades() {
    return Stream.of(
        Arguments.of("exit before entry", EXIT, ENTRY, 100.0, 125.0, 10.0, 1000.0, 1250.0),
        Arguments.of("zero entry price", ENTRY, EXIT, 0.0, 125.0, 10.0, 1000.0, 1250.0),
        Arguments.of("negative exit price", ENTRY, EXIT, 100.0, -1.0, 10.0, 1000.0, 1250.0),
        Arguments.of("zero shares", ENTRY, EXIT, 100.0, 125.0, 0.0, 1000.0, 1250.0),
        Arguments.of("negative entry capital", ENTRY, EXIT, 100.0, 125.0, 10.0, -1.0, 1250.0),
        Arguments.of("zero exit capital", ENTRY, EXIT, 100.0, 125.0, 10.0, 1000.0, 0.0));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidTrades")
  void rejects_exit_before_entry_and_non_positive_values(
      String description,
      LocalDate entryDate,
      LocalDate exitDate,
      double entryPrice,
      double exitPrice,
      double shares,
      double entryCapital,
      double exitCapital) {
    assertThatThrownBy(() ->
            new Trade(
                entryDate,
                entryPrice,
                exitDate,
                exitPrice,
                shares,
                entryCapital,
                exitCapital,
                false))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
