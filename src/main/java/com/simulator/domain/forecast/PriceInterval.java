package com.simulator.domain.forecast;

public record PriceInterval(double lower, double upper) {

  public PriceInterval {
    // Negado para que NaN también se rechace.
    if (!(lower <= upper)) {
      throw new IllegalArgumentException("lower must not exceed upper");
    }
  }
}
