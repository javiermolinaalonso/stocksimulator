package com.simulator.domain.backtest;

import com.simulator.domain.model.Candle;
import java.time.YearMonth;
import java.util.List;

public record BacktestSettings(
    double initialCapital, double commissionPercent, double monthlyContribution) {

  private static final double MAX_COMMISSION_PERCENT = 5.0;

  public BacktestSettings {
    if (!Double.isFinite(initialCapital) || initialCapital < 0) {
      throw new IllegalArgumentException("initialCapital must be finite and not negative");
    }
    if (!Double.isFinite(commissionPercent)
        || commissionPercent < 0
        || commissionPercent > MAX_COMMISSION_PERCENT) {
      throw new IllegalArgumentException("commissionPercent must be within [0, 5]");
    }
    if (!Double.isFinite(monthlyContribution) || monthlyContribution < 0) {
      throw new IllegalArgumentException("monthlyContribution must be finite and not negative");
    }
    if (initialCapital == 0 && monthlyContribution == 0) {
      throw new IllegalArgumentException(
          "initialCapital and monthlyContribution cannot both be zero");
    }
  }

  public BacktestSettings(double initialCapital, double commissionPercent) {
    this(initialCapital, commissionPercent, 0.0);
  }

  // La sesión 0 abona porque es la primera de su mes dentro del backtest: así hay un abono por mes
  // natural de la serie y un capital inicial 0 tiene dinero desde el primer día. Se accede a la
  // lista antes de decidir para que una sesión fuera de la serie falle también sin aportación.
  public double contributionOn(List<Candle> candles, int session) {
    YearMonth month = YearMonth.from(candles.get(session).date());
    boolean firstOfMonth =
        session == 0 || !month.equals(YearMonth.from(candles.get(session - 1).date()));
    return firstOfMonth ? monthlyContribution : 0.0;
  }

  public double commissionRate() {
    return commissionPercent / 100.0;
  }

  // La comisión es c sobre el importe negociado, así que shares·p·(1 + c) agota el efectivo.
  // Única fuente de estas fórmulas: las usa `Portfolio`, para la estrategia y para el DCA.
  public double sharesBought(double cash, double price) {
    return cash / (price * (1.0 + commissionRate()));
  }

  public double proceeds(double shares, double price) {
    return shares * price * (1.0 - commissionRate());
  }
}
