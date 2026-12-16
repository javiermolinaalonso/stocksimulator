package com.simulator.domain.option;

import com.simulator.domain.model.Candle;
import java.util.List;
import java.util.Objects;

public final class ImpliedVolatilitySurfaces {

  private final EquitySurfaceProfile profile;

  public ImpliedVolatilitySurfaces(EquitySurfaceProfile profile) {
    this.profile = Objects.requireNonNull(profile, "profile");
  }

  public double dividendYield() {
    return profile.dividendYield();
  }

  // Sin estado ni caché: la superficie es función pura de las velas hasta la sesión, así que una
  // sesión da la misma superficie sea cual sea lo calculado antes y sea cual sea el origen.
  public ImpliedVolatilitySurface at(
      List<Candle> candles, int sessionIndex, List<ScheduledEventMove> events) {
    CandleVolatility estimate = CandleVolatility.at(candles, sessionIndex);
    return new ImpliedVolatilitySurface(
        candles.get(sessionIndex).date(),
        estimate.shortTermVolatility(),
        estimate.longRunVolatility(),
        profile.parametersFor(estimate.semideviationRatio()),
        events);
  }
}
