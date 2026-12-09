package com.simulator.domain.market;

public class UnknownTickerException extends RuntimeException {

  private final String symbol;

  public UnknownTickerException(String symbol) {
    super("unknown ticker: " + symbol);
    this.symbol = symbol;
  }

  public String symbol() {
    return symbol;
  }
}
