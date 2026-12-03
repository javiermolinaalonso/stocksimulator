package com.simulator.domain.backtest;

import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.TradingStrategy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class BacktestEngine {

  public BacktestResult run(
      List<Candle> candles,
      TradingStrategy strategy,
      StrategyParameters parameters,
      BacktestSettings settings) {
    if (candles.isEmpty()) {
      throw new IllegalArgumentException("candles must not be empty");
    }
    StrategySignals evaluation = strategy.evaluate(candles, parameters);
    List<Signal> signals = evaluation.signals();
    if (signals.size() != candles.size()) {
      throw new IllegalArgumentException("strategy must return one signal per candle");
    }
    Account account = new Account(settings);
    List<Double> equityCurve = new ArrayList<>(candles.size());
    int last = candles.size() - 1;
    for (int t = 0; t <= last; t++) {
      Candle candle = candles.get(t);
      // La señal de t − 1 se decide con su cierre: la primera ejecución posible es esta apertura.
      if (t > 0) {
        account.execute(signals.get(t - 1), candle.date(), candle.open());
      }
      // La señal de la última vela no tiene apertura siguiente; lo que quede abierto se liquida al
      // cierre para que la equity final sea efectivo neto de comisión.
      if (t == last) {
        account.closeAtEnd(candle.date(), candle.close());
      }
      equityCurve.add(account.equity(candle.close()));
    }
    List<Trade> trades = account.trades();
    return new BacktestResult(
        trades,
        BacktestMetricsCalculator.calculate(candles, trades, equityCurve, settings),
        evaluation.indicators());
  }

  // Estado mutable de una sola ejecución: así el motor sigue sin estado y es reentrante.
  private static final class Account {

    private final BacktestSettings settings;
    private final List<Trade> trades = new ArrayList<>();
    private double cash;
    private Position position;

    Account(BacktestSettings settings) {
      this.settings = settings;
      this.cash = settings.initialCapital();
    }

    void execute(Signal signal, LocalDate date, double price) {
      if (signal == Signal.BUY && position == null) {
        position = new Position(date, price, settings.sharesBought(cash, price), cash);
      } else if (signal == Signal.SELL && position != null) {
        close(date, price, false);
      }
    }

    void closeAtEnd(LocalDate date, double price) {
      if (position != null) {
        close(date, price, true);
      }
    }

    // Con posición abierta se valora a mercado sin comisión de salida: solo se paga al vender.
    double equity(double close) {
      return position == null ? cash : position.shares() * close;
    }

    List<Trade> trades() {
      return trades;
    }

    private void close(LocalDate date, double price, boolean closedAtEnd) {
      cash = settings.proceeds(position.shares(), price);
      trades.add(
          new Trade(
              position.entryDate(),
              position.entryPrice(),
              date,
              price,
              position.shares(),
              position.entryCapital(),
              cash,
              closedAtEnd));
      position = null;
    }
  }

  private record Position(
      LocalDate entryDate, double entryPrice, double shares, double entryCapital) {}
}
