package com.simulator.domain.backtest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// Estado mutable de una sola ejecución: así el motor sigue sin estado y es reentrante.
final class Portfolio {

  private final BacktestSettings settings;
  private final List<Trade> trades = new ArrayList<>();
  // Cada compra por separado: la posición ampliada solo guarda la media y pierde los lotes.
  private final List<Position> purchases = new ArrayList<>();
  private double cash;
  private double contributed;
  // Participaciones del índice ponderado por tiempo: los depósitos las crean sin mover su valor.
  private double units;
  private Position position;

  Portfolio(BacktestSettings settings) {
    this.settings = settings;
    this.cash = settings.initialCapital();
    this.contributed = settings.initialCapital();
    this.units = settings.initialCapital() > 0 ? 1.0 : 0.0;
  }

  void deposit(double amount, double open) {
    if (amount == 0) {
      return;
    }
    // El valor previo al abono fija el precio de las nuevas participaciones; sin participaciones
    // (capital inicial 0) el primer abono define la unidad.
    double valueBefore = equity(open);
    units = units == 0 ? 1.0 : units + amount * units / valueBefore;
    cash += amount;
    contributed += amount;
  }

  // Invierte todo el efectivo, aportaciones incluidas; con posición abierta la amplía y el precio
  // de entrada pasa a ser la media ponderada por acciones. Solo la primera compra conserva el
  // precio exacto, para que sin aportaciones el resultado no cambie ni un bit.
  void buy(LocalDate date, double price) {
    if (cash <= 0) {
      return;
    }
    double bought = settings.sharesBought(cash, price);
    purchases.add(new Position(date, price, bought, cash));
    if (position == null) {
      position = new Position(date, price, bought, cash);
    } else {
      double shares = position.shares() + bought;
      double entryPrice = (position.shares() * position.entryPrice() + bought * price) / shares;
      position =
          new Position(position.entryDate(), entryPrice, shares, position.entryCapital() + cash);
    }
    cash = 0.0;
  }

  void sell(LocalDate date, double price) {
    if (position != null) {
      close(date, price, false);
    }
  }

  void closeAtEnd(LocalDate date, double price) {
    if (position != null) {
      close(date, price, true);
    }
  }

  // Con posición abierta se valora a mercado sin comisión de salida: solo se paga al vender.
  double equity(double price) {
    return position == null ? cash : cash + position.shares() * price;
  }

  double unitValue(double price) {
    return equity(price) / units;
  }

  double cash() {
    return cash;
  }

  double contributed() {
    return contributed;
  }

  List<Trade> trades() {
    return trades;
  }

  // Cada compra cerrada al precio dado, sin tocar el estado: mide cuántas habrían ganado.
  List<Trade> purchasesClosedAt(LocalDate date, double price) {
    return purchases.stream().map(purchase -> trade(purchase, date, price, true)).toList();
  }

  private void close(LocalDate date, double price, boolean closedAtEnd) {
    Trade trade = trade(position, date, price, closedAtEnd);
    cash += trade.exitCapital();
    trades.add(trade);
    position = null;
  }

  private Trade trade(Position lot, LocalDate date, double price, boolean closedAtEnd) {
    return new Trade(
        lot.entryDate(),
        lot.entryPrice(),
        date,
        price,
        lot.shares(),
        lot.entryCapital(),
        settings.proceeds(lot.shares(), price),
        closedAtEnd);
  }

  private record Position(
      LocalDate entryDate, double entryPrice, double shares, double entryCapital) {}
}
