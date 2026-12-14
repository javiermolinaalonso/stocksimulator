package com.simulator.domain.backtest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// Estado mutable de una sola ejecución: así el motor sigue sin estado y es reentrante.
final class Portfolio {

  private final BacktestSettings settings;
  private final List<Trade> trades = new ArrayList<>();
  private final List<Lot> lots = new ArrayList<>();
  private double cash;
  private double contributed;
  // Participaciones del índice ponderado por tiempo: los depósitos las crean sin mover su valor.
  private double units;
  // Total de acciones de los lotes abiertos, sumado en orden de compra: patrimonio y abono de
  // efectivo salen de él y no de recorrer los lotes, así la cuenta es la misma que con una sola
  // posición agregada.
  private double shares;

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

  // Invierte todo el efectivo, aportaciones incluidas, en un lote propio: cada compra conserva su
  // fecha, su precio exacto y su capital aunque ya haya otras abiertas.
  void buy(LocalDate date, double price) {
    if (cash <= 0) {
      return;
    }
    double bought = settings.sharesBought(cash, price);
    lots.add(new Lot(date, price, bought, cash));
    shares += bought;
    cash = 0.0;
  }

  void sell(LocalDate date, double price) {
    close(date, price, false);
  }

  void closeAtEnd(LocalDate date, double price) {
    close(date, price, true);
  }

  // Con lotes abiertos se valoran a mercado sin comisión de salida: solo se paga al vender.
  double equity(double price) {
    return lots.isEmpty() ? cash : cash + shares * price;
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

  // El efectivo se abona sobre el total de acciones y no como suma de los exitCapital de los
  // lotes: esa suma difiere unos ulp y movería el capital final.
  private void close(LocalDate date, double price, boolean closedAtEnd) {
    if (lots.isEmpty()) {
      return;
    }
    for (Lot lot : lots) {
      trades.add(
          new Trade(
              lot.entryDate(),
              lot.entryPrice(),
              date,
              price,
              lot.shares(),
              lot.entryCapital(),
              settings.proceeds(lot.shares(), price),
              closedAtEnd));
    }
    cash += settings.proceeds(shares, price);
    lots.clear();
    shares = 0.0;
  }

  private record Lot(LocalDate entryDate, double entryPrice, double shares, double entryCapital) {}
}
