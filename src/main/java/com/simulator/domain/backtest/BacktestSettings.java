package com.simulator.domain.backtest;

public record BacktestSettings(double initialCapital, double commissionPercent) {

  private static final double MAX_COMMISSION_PERCENT = 5.0;

  public BacktestSettings {
    if (!Double.isFinite(initialCapital) || initialCapital <= 0) {
      throw new IllegalArgumentException("initialCapital must be finite and positive");
    }
    if (!Double.isFinite(commissionPercent)
        || commissionPercent < 0
        || commissionPercent > MAX_COMMISSION_PERCENT) {
      throw new IllegalArgumentException("commissionPercent must be within [0, 5]");
    }
  }

  public double commissionRate() {
    return commissionPercent / 100.0;
  }

  // La comisión es c sobre el importe negociado, así que shares·p·(1 + c) agota el efectivo.
  // Única fuente de estas fórmulas: las usan el motor y el buy & hold.
  public double sharesBought(double cash, double price) {
    return cash / (price * (1.0 + commissionRate()));
  }

  public double proceeds(double shares, double price) {
    return shares * price * (1.0 - commissionRate());
  }
}
