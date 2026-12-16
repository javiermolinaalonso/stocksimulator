package com.simulator.domain.calibration;

import com.simulator.domain.model.Candle;
import com.simulator.domain.rates.RateCurve;
import java.util.List;
import java.util.Objects;

public record CalibrationSample(MarketSnapshot snapshot, List<Candle> candles, RateCurve curve) {

  public CalibrationSample {
    Objects.requireNonNull(snapshot, "snapshot");
    Objects.requireNonNull(curve, "curve");
    candles = List.copyOf(candles);
  }
}
