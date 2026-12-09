package com.simulator.domain.market;

public class MarketDataNotConfiguredException extends RuntimeException {

  public MarketDataNotConfiguredException(String reason) {
    super(reason);
  }
}
