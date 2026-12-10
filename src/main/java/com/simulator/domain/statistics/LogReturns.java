package com.simulator.domain.statistics;

import com.simulator.domain.model.Candle;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

public final class LogReturns {

  private LogReturns() {}

  // ln(c_t / c_{t−1}) en lugar de ln(c_t) − ln(c_{t−1}): con cierres de orden 100 la resta
  // cancela casi toda la mantisa y deja un error absoluto de ~1e-15 por rendimiento.
  public static double[] of(List<Candle> candles) {
    Objects.requireNonNull(candles, "candles");
    return IntStream.range(1, candles.size())
        .mapToDouble(t -> Math.log(candles.get(t).close() / candles.get(t - 1).close()))
        .toArray();
  }
}
