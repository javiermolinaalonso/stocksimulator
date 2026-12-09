package com.simulator.domain.market;

public class TickerNotInPlanException extends RuntimeException {

  private final String symbol;

  public TickerNotInPlanException(String symbol) {
    super("ticker not in plan: " + symbol);
    this.symbol = symbol;
  }

  public String symbol() {
    return symbol;
  }
}
