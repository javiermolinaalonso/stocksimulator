package com.simulator.domain.strategy;

/** La señal en t se decide con el cierre de t; cuándo se ejecuta lo fija el motor de backtest. */
public enum Signal {
  NONE,
  BUY,
  SELL
}
