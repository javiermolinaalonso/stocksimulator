package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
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

  // Dos compras con la posición abierta: 1000 a 10 (100 acciones) y 500 a 8 (62.5 acciones).
  private static Portfolio twoLots() {
    Portfolio portfolio = portfolio(1000, 0, 500);
    portfolio.buy(D1, 10);
    portfolio.deposit(500, 8);
    portfolio.buy(D2, 8);
    return portfolio;
  }

  @Test
  void buy_with_an_open_position_opens_a_new_lot() {
    Portfolio portfolio = twoLots();
    portfolio.buy(D3, 9);

    portfolio.closeAtEnd(D3, 9);

    // La tercera compra no tiene efectivo y no abre lote.
    assertThat(portfolio.trades()).hasSize(2);
    assertLot(portfolio.trades().get(0), D1, 10.0, 100.0, 1000.0, D3, 9.0, 900.0, true);
    assertLot(portfolio.trades().get(1), D2, 8.0, 62.5, 500.0, D3, 9.0, 562.5, true);
  }

  @Test
  void sell_closes_every_open_lot_on_the_same_date() {
    Portfolio portfolio = twoLots();

    portfolio.sell(D3, 12);

    assertThat(portfolio.trades()).hasSize(2);
    assertLot(portfolio.trades().get(0), D1, 10.0, 100.0, 1000.0, D3, 12.0, 1200.0, false);
    assertLot(portfolio.trades().get(1), D2, 8.0, 62.5, 500.0, D3, 12.0, 750.0, false);
    assertThat(portfolio.cash()).isCloseTo(1950.0, within(TOLERANCE));
    assertThat(portfolio.equity(5)).isCloseTo(1950.0, within(TOLERANCE));
  }

  @Test
  void equity_marks_the_shares_of_every_open_lot() {
    Portfolio portfolio = twoLots();

    assertThat(portfolio.cash()).isEqualTo(0.0);
    assertThat(portfolio.equity(9)).isCloseTo(162.5 * 9, within(TOLERANCE));
  }

  @Test
  void the_first_lot_entry_capital_is_the_accumulated_cash() {
    Portfolio portfolio = portfolio(1000, 0, 500);
    portfolio.deposit(500, 10);

    portfolio.buy(D1, 10);
    portfolio.closeAtEnd(D2, 10);

    assertThat(portfolio.trades()).hasSize(1);
    assertThat(portfolio.trades().getFirst().entryCapital()).isEqualTo(1500.0);
  }

  @Test
  void closing_several_lots_credits_the_proceeds_of_their_total_shares() {
    BacktestSettings settings = new BacktestSettings(1000, 0.1, 700);
    Portfolio portfolio = new Portfolio(settings);
    portfolio.buy(D1, 10.3);
    portfolio.deposit(700, 9.7);
    portfolio.buy(D2, 9.7);
    double total = settings.sharesBought(1000, 10.3) + settings.sharesBought(700, 9.7);

    assertThat(portfolio.equity(11.1)).isEqualTo(total * 11.1);

    portfolio.closeAtEnd(D3, 11.1);

    // El efectivo acreditado es el del total de acciones, como la posición agregada de antes.
    assertThat(portfolio.cash()).isEqualTo(settings.proceeds(total, 11.1));
    double lotProceeds = portfolio.trades().stream().mapToDouble(Trade::exitCapital).sum();
    assertThat(lotProceeds).isCloseTo(portfolio.cash(), within(TOLERANCE));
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
      Trade lot,
      LocalDate entry,
      double price,
      double shares,
      double invested,
      LocalDate exit,
      double exitPrice,
      double proceeds,
      boolean closedAtEnd) {
    assertThat(lot.entryDate()).isEqualTo(entry);
    assertThat(lot.entryPrice()).isEqualTo(price);
    assertThat(lot.exitDate()).isEqualTo(exit);
    assertThat(lot.exitPrice()).isEqualTo(exitPrice);
    assertThat(lot.shares()).isCloseTo(shares, within(TOLERANCE));
    assertThat(lot.entryCapital()).isCloseTo(invested, within(TOLERANCE));
    assertThat(lot.exitCapital()).isCloseTo(proceeds, within(TOLERANCE));
    assertThat(lot.closedAtEnd()).isEqualTo(closedAtEnd);
  }

  @Test
  void each_lot_pays_commission_on_both_sides() {
    Portfolio portfolio = portfolio(1000, 1, 0);
    portfolio.buy(D1, 10);

    portfolio.closeAtEnd(D3, 9);

    // Acciones 1000 / (10 x 1.01); al cerrar a 9 se cobra otro 1 %: x 9 x 0.99.
    double shares = 1000.0 / 10.1;
    assertThat(portfolio.trades()).hasSize(1);
    assertLot(
        portfolio.trades().getFirst(),
        D1,
        10.0,
        shares,
        1000.0,
        D3,
        9.0,
        shares * 9.0 * 0.99,
        true);
  }

  @Test
  void closing_without_lots_records_no_trade() {
    Portfolio portfolio = portfolio(0, 0, 100);

    portfolio.sell(D2, 9);
    portfolio.buy(D1, 10);
    portfolio.closeAtEnd(D3, 9);

    assertThat(portfolio.trades()).isEmpty();
    assertThat(portfolio.cash()).isEqualTo(0.0);
  }

  @Test
  void trades_keep_every_lot_across_positions() {
    Portfolio portfolio = portfolio(1000, 0, 0);
    portfolio.buy(D1, 10);
    portfolio.sell(D2, 12);
    portfolio.buy(D3, 11);

    portfolio.closeAtEnd(D3, 9);

    // 1000 → 100 acciones a 10, vendidas a 12 dan 1200 → 1200 / 11 acciones a 11.
    assertThat(portfolio.trades()).hasSize(2);
    assertLot(portfolio.trades().get(0), D1, 10.0, 100.0, 1000.0, D2, 12.0, 1200.0, false);
    assertLot(
        portfolio.trades().get(1),
        D3,
        11.0,
        1200.0 / 11.0,
        1200.0,
        D3,
        9.0,
        1200.0 / 11.0 * 9.0,
        true);
  }

  @Test
  void equity_marks_shares_without_exit_commission() {
    Portfolio portfolio = portfolio(1000, 1, 100);
    portfolio.buy(D1, 10);

    portfolio.deposit(100, 10);

    assertThat(portfolio.equity(10)).isCloseTo(100.0 + 990.0990099009901, within(TOLERANCE));
  }
}
