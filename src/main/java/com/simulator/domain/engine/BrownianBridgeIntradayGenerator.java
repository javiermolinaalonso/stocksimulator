package com.simulator.domain.engine;

import com.simulator.domain.model.Candle;
import java.time.LocalDate;

public record BrownianBridgeIntradayGenerator(int steps) implements IntradayGenerator {

  public static final int DEFAULT_STEPS = 8;

  public BrownianBridgeIntradayGenerator() {
    this(DEFAULT_STEPS);
  }

  public BrownianBridgeIntradayGenerator {
    if (steps < 2) {
      throw new IllegalArgumentException("steps must be >= 2");
    }
  }

  @Override
  public Candle generate(
      LocalDate date,
      double open,
      double close,
      double logVolatility,
      long volume,
      RandomProvider random) {
    double logOpen = Math.log(open);
    double logClose = Math.log(close);
    double high = Math.max(open, close);
    double low = Math.min(open, close);
    for (int step = 1; step < steps; step++) {
      double t = (double) step / steps;
      double bridge = Math.sqrt(t * (1 - t)) * logVolatility * random.nextGaussian();
      double price = Math.exp(logOpen + (logClose - logOpen) * t + bridge);
      high = Math.max(high, price);
      low = Math.min(low, price);
    }
    return new Candle(date, open, high, low, close, volume);
  }
}
