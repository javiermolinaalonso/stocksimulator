package com.simulator.domain.market;

public class MarketDataUnavailableException extends RuntimeException {

  public MarketDataUnavailableException(String reason, Throwable cause) {
    super(reason, cause);
  }
}
