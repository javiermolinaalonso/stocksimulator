package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortfolioTest {

  // Las cifras de los casos son exactas o con un error de redondeo de pocos ulp.
  private static final double TOLERANCE = 1e-9;

  private static final LocalDate D1 = LocalDate.of(2026, 1, 2);
  private static final LocalDate D2 = LocalDate.of(2026, 1, 5);
  private static final LocalDate D3 = LocalDate.of(2026, 1, 6);

  private static Portfolio portfolio(double capital, double commissionPercent, double monthly) {
    return new Portfolio(new BacktestSettings(capital, commissionPercent, monthly));
  }

  @Test
  void starts_with_the_initial_capital() {
    Portfolio portfolio = portfolio(1000, 0, 100);

    assertThat(portfolio.cash()).isEqualTo(1000.0);
    assertThat(portfolio.contributed()).isEqualTo(1000.0);
    assertThat(portfolio.equity(7)).isEqualTo(1000.0);
    assertThat(portfolio.unitValue(7)).isEqualTo(1000.0);
    assertThat(portfolio.trades()).isEmpty();
  }

  @Test
  void deposit_adds_cash_and_contributed_capital() {
    Portfolio portfolio = portfolio(1000, 0, 200);

    portfolio.deposit(200, 10);

    assertThat(portfolio.cash()).isEqualTo(1200.0);
    assertThat(portfolio.contributed()).isEqualTo(1200.0);
  }

  @Test
  void zero_deposit_changes_nothing() {
    Portfolio portfolio = portfolio(1000, 0, 100);
    portfolio.buy(D1, 10);
    double cash = portfolio.cash();
    double contributed = portfolio.contributed();
    double unitValue = portfolio.unitValue(12);

    portfolio.deposit(0, 10);

    assertThat(portfolio.cash()).isEqualTo(cash);
    assertThat(portfolio.contributed()).isEqualTo(contributed);
    assertThat(portfolio.unitValue(12)).isEqualTo(unitValue);
  }

  @Test
  void buy_invests_all_cash_including_deposits() {
    Portfolio portfolio = portfolio(1000, 0, 200);
    portfolio.deposit(200, 12);

    portfolio.buy(D1, 12);

    assertThat(portfolio.cash()).isEqualTo(0.0);
    assertThat(portfolio.equity(15)).isCloseTo(1500.0, within(TOLERANCE));
  }

  @Test
  void buy_without_cash_does_nothing() {
    Portfolio portfolio = portfolio(0, 0, 100);

    portfolio.buy(D1, 10);
    portfolio.closeAtEnd(D2, 11);

    assertThat(portfolio.trades()).isEmpty();
    assertThat(portfolio.cash()).isEqualTo(0.0);
    assertThat(portfolio.equity(11)).isEqualTo(0.0);
  }

  @Test
  void single_buy_keeps_the_exact_entry_price() {
    Portfolio portfolio = portfolio(1000, 0, 100);

    portfolio.buy(D1, 12.0);
    portfolio.closeAtEnd(D2, 13.0);

    assertThat(portfolio.trades()).hasSize(1);
    assertThat(portfolio.trades().getFirst().entryPrice()).isEqualTo(12.0);
  }

  @Test
  void buy_with_an_open_position_tops_it_up() {
    Portfolio portfolio = portfolio(1000, 0, 500);
    portfolio.buy(D1, 10);
    portfolio.deposit(500, 8);

    portfolio.buy(D2, 8);
    portfolio.closeAtEnd(D3, 9);

    assertThat(portfolio.trades()).hasSize(1);
    Trade trade = portfolio.trades().getFirst();
    assertThat(trade.entryDate()).isEqualTo(D1);
    assertThat(trade.shares()).isCloseTo(162.5, within(TOLERANCE));
    assertThat(trade.entryCapital()).isCloseTo(1500.0, within(TOLERANCE));
    // Media ponderada por acciones: 1500 / 162.5.
    assertThat(trade.entryPrice()).isCloseTo(9.230769230769232, within(TOLERANCE));
    assertThat(trade.exitCapital()).isCloseTo(1462.5, within(TOLERANCE));
    assertThat(trade.exitDate()).isEqualTo(D3);
    assertThat(trade.closedAtEnd()).isTrue();
  }

  @Test
  void sell_liquidates_and_later_deposits_stay_as_cash() {
    Portfolio portfolio = portfolio(1000, 0, 100);
    portfolio.buy(D1, 10);

    portfolio.sell(D2, 12);

    assertThat(portfolio.cash()).isCloseTo(1200.0, within(TOLERANCE));

    portfolio.deposit(100, 12);

    assertThat(portfolio.cash()).isCloseTo(1300.0, within(TOLERANCE));
    assertThat(portfolio.equity(5)).isCloseTo(1300.0, within(TOLERANCE));
    assertThat(portfolio.trades()).hasSize(1);
    Trade trade = portfolio.trades().getFirst();
    assertThat(trade.exitCapital()).isCloseTo(1200.0, within(TOLERANCE));
    assertThat(trade.closedAtEnd()).isFalse();
  }

  @Test
  void unit_value_ignores_deposits() {
    Portfolio portfolio = portfolio(1000, 0, 1000);
    portfolio.buy(D1, 10);

    // Cartera previa al abono: 100 acciones x 8 = 800 → 1 + 1000 / 800 = 2.25 participaciones.
    portfolio.deposit(1000, 8);

    assertThat(portfolio.unitValue(8)).isCloseTo(800.0, within(TOLERANCE));
    assertThat(portfolio.unitValue(10)).isCloseTo(2000.0 / 2.25, within(TOLERANCE));
  }

  @Test
  void first_deposit_without_initial_capital_sets_the_unit_value() {
    Portfolio portfolio = portfolio(0, 0, 500);

    portfolio.deposit(500, 10);

    assertThat(portfolio.unitValue(10)).isCloseTo(500.0, within(TOLERANCE));

    portfolio.buy(D1, 10);

    assertThat(portfolio.unitValue(12)).isCloseTo(600.0, within(TOLERANCE));
  }

  private static void assertLot(
      Trade lot, LocalDate entry, double price, double shares, double invested, double proceeds) {
    assertThat(lot.entryDate()).isEqualTo(entry);
    assertThat(lot.entryPrice()).isEqualTo(price);
    assertThat(lot.exitDate()).isEqualTo(D3);
    assertThat(lot.exitPrice()).isEqualTo(9.0);
    assertThat(lot.shares()).isCloseTo(shares, within(TOLERANCE));
    assertThat(lot.entryCapital()).isCloseTo(invested, within(TOLERANCE));
    assertThat(lot.exitCapital()).isCloseTo(proceeds, within(TOLERANCE));
    assertThat(lot.closedAtEnd()).isTrue();
  }

  @Test
  void purchases_closed_at_list_one_lot_per_executed_buy() {
    Portfolio portfolio = portfolio(1000, 0, 500);
    portfolio.buy(D1, 10);
    portfolio.deposit(500, 8);
    portfolio.buy(D2, 8);
    portfolio.buy(D3, 9);

    List<Trade> lots = portfolio.purchasesClosedAt(D3, 9);

    // Lote 1: 1000 / 10 = 100 acciones, valen 100 x 9 = 900. Lote 2: 500 / 8 = 62.5 acciones,
    // valen 62.5 x 9 = 562.5. La tercera compra no tiene efectivo y no cuenta.
    assertThat(lots).hasSize(2);
    assertLot(lots.get(0), D1, 10.0, 100.0, 1000.0, 900.0);
    assertLot(lots.get(1), D2, 8.0, 62.5, 500.0, 562.5);
  }

  @Test
  void purchases_closed_at_charge_commission_on_both_sides() {
    Portfolio portfolio = portfolio(1000, 1, 0);
    portfolio.buy(D1, 10);

    List<Trade> lots = portfolio.purchasesClosedAt(D3, 9);

    // Acciones 1000 / (10 x 1.01); al cerrar a 9 se cobra otro 1 %: x 9 x 0.99.
    double shares = 1000.0 / 10.1;
    assertThat(lots).hasSize(1);
    assertLot(lots.getFirst(), D1, 10.0, shares, 1000.0, shares * 9.0 * 0.99);
  }

  @Test
  void purchases_closed_at_is_empty_without_buys() {
    Portfolio portfolio = portfolio(0, 0, 100);

    assertThat(portfolio.purchasesClosedAt(D3, 9)).isEmpty();

    portfolio.buy(D1, 10);

    assertThat(portfolio.purchasesClosedAt(D3, 9)).isEmpty();
  }

  @Test
  void purchases_record_every_buy_even_after_a_sell() {
    Portfolio portfolio = portfolio(1000, 0, 0);
    portfolio.buy(D1, 10);
    portfolio.sell(D2, 12);
    portfolio.buy(D3, 11);

    List<Trade> lots = portfolio.purchasesClosedAt(D3, 9);

    // Capital 1000 → 100 acciones a 10; vendidas a 12 dan 1200 → 1200 / 11 acciones a 11.
    assertThat(lots).hasSize(2);
    assertLot(lots.get(0), D1, 10.0, 100.0, 1000.0, 900.0);
    assertLot(lots.get(1), D3, 11.0, 1200.0 / 11.0, 1200.0, 1200.0 / 11.0 * 9.0);
  }

  @Test
  void equity_marks_shares_without_exit_commission() {
    Portfolio portfolio = portfolio(1000, 1, 100);
    portfolio.buy(D1, 10);

    portfolio.deposit(100, 10);

    assertThat(portfolio.equity(10)).isCloseTo(100.0 + 990.0990099009901, within(TOLERANCE));
  }
}
