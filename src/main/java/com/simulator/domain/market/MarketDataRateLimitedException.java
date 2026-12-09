package com.simulator.domain.market;

public class MarketDataRateLimitedException extends RuntimeException {

  public MarketDataRateLimitedException(String reason) {
    super(reason);
  }
}
