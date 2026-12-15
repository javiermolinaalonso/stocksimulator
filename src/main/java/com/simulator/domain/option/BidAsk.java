package com.simulator.domain.option;

record BidAsk(double bid, double ask) {

  BidAsk {
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(Double.isFinite(bid) && Double.isFinite(ask) && bid >= 0 && bid <= ask)) {
      throw new IllegalArgumentException(
          "La horquilla debe cumplir 0 <= bid <= ask y ser finita: " + bid + " / " + ask);
    }
  }
}
