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
    Portfolio portfolio = new Portfolio(settings);
    List<Double> equityCurve = new ArrayList<>(candles.size());
    int last = candles.size() - 1;
    for (int t = 0; t <= last; t++) {
      Candle candle = candles.get(t);
      // El abono entra antes de las órdenes: un BUY de esta apertura ya puede invertirlo.
      portfolio.deposit(settings.contributionOn(candles, t), candle.open());
      // La señal de t − 1 se decide con su cierre: la primera ejecución posible es esta apertura.
      if (t > 0) {
        execute(portfolio, signals.get(t - 1), candle.date(), candle.open());
      }
      // La señal de la última vela no tiene apertura siguiente; lo que quede abierto se liquida al
      // cierre para que la equity final sea efectivo neto de comisión.
      if (t == last) {
        portfolio.closeAtEnd(candle.date(), candle.close());
      }
      equityCurve.add(portfolio.equity(candle.close()));
    }
    List<Trade> trades = portfolio.trades();
    return new BacktestResult(
        trades,
        BacktestMetricsCalculator.calculate(candles, trades, equityCurve, settings),
        evaluation.indicators());
  }

  private static void execute(Portfolio portfolio, Signal signal, LocalDate date, double price) {
    switch (signal) {
      case BUY -> portfolio.buy(date, price);
      case SELL -> portfolio.sell(date, price);
      case NONE -> {}
    }
  }
}
