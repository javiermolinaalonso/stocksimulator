package com.simulator.domain.backtest;

import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.SignalExecution;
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
    SignalExecution execution = strategy.execution();
    Portfolio portfolio = new Portfolio(settings);
    // Mismo Portfolio que la estrategia con un BUY en cada apertura: sin fórmula de compra propia.
    Portfolio dca = new Portfolio(settings);
    List<Double> unitValues = new ArrayList<>(candles.size());
    List<Double> dcaUnitValues = new ArrayList<>(candles.size());
    List<Contribution> contributions = new ArrayList<>();
    List<Double> strategyEquity = new ArrayList<>(candles.size());
    List<Double> dcaEquity = new ArrayList<>(candles.size());
    List<Double> contributedCapital = new ArrayList<>(candles.size());
    double uninvestedCash = 0.0;
    int last = candles.size() - 1;
    for (int t = 0; t <= last; t++) {
      Candle candle = candles.get(t);
      // El abono entra antes de las órdenes: un BUY de esta sesión ya puede invertirlo.
      double contribution = settings.contributionOn(candles, t);
      portfolio.deposit(contribution, candle.open());
      dca.deposit(contribution, candle.open());
      // El capital inicial se lista junto al abono de la primera sesión para que la suma de la
      // lista sea exactamente el capital aportado de las métricas.
      double paidIn = t == 0 ? settings.initialCapital() + contribution : contribution;
      if (paidIn > 0) {
        contributions.add(new Contribution(candle.date(), paidIn));
      }
      dca.buy(candle.date(), candle.open());
      // La señal de t − 1 se decide con su cierre: la primera ejecución posible es esta apertura.
      if (execution == SignalExecution.NEXT_OPEN && t > 0) {
        execute(portfolio, signals.get(t - 1), candle.date(), candle.open());
      }
      // Antes de leer uninvestedCash y liquidar: una orden a este cierre aún cuenta.
      if (execution == SignalExecution.SAME_CLOSE) {
        execute(portfolio, signals.get(t), candle.date(), candle.close());
      }
      // Lo que quede abierto se liquida al último cierre para que la equity final sea efectivo neto
      // de comisión.
      if (t == last) {
        uninvestedCash = portfolio.cash();
        portfolio.closeAtEnd(candle.date(), candle.close());
        dca.closeAtEnd(candle.date(), candle.close());
      }
      unitValues.add(portfolio.unitValue(candle.close()));
      dcaUnitValues.add(dca.unitValue(candle.close()));
      strategyEquity.add(portfolio.equity(candle.close()));
      dcaEquity.add(dca.equity(candle.close()));
      contributedCapital.add(portfolio.contributed());
    }
    List<Trade> trades = portfolio.trades();
    double lastClose = candles.getLast().close();
    AccountHistory history =
        new AccountHistory(
            unitValues, portfolio.equity(lastClose), portfolio.contributed(), uninvestedCash);
    // El DCA invierte todo en cada compra, así que no le queda efectivo sin invertir.
    AccountHistory dcaHistory =
        new AccountHistory(dcaUnitValues, dca.equity(lastClose), dca.contributed(), 0.0);
    List<Trade> dcaPurchases = dca.trades();
    return new BacktestResult(
        trades,
        BacktestMetricsCalculator.calculate(
            candles, trades, history, dcaPurchases, dcaHistory, settings),
        evaluation.indicators(),
        contributions,
        new EquityCurve(strategyEquity, dcaEquity, contributedCapital));
  }

  private static void execute(Portfolio portfolio, Signal signal, LocalDate date, double price) {
    switch (signal) {
      case BUY -> portfolio.buy(date, price);
      case SELL -> portfolio.sell(date, price);
      case NONE -> {}
    }
  }
}
