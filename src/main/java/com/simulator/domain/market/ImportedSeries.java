package com.simulator.domain.market;

import com.simulator.domain.engine.GeometricBrownianMotionModel;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class ImportedSeries {

  private ImportedSeries() {}

  // Una serie real no tiene semilla ni modelo de generación: la semilla y los ajustes del browniano
  // van a 0 porque no aplican (la API no publica el modelo de estas series), y la primera sesión
  // hace de fecha y precio iniciales.
  public static SimulationResult toResult(
      UUID id, String ticker, AssetOrigin.Imported origin, List<Candle> candles) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(origin, "origin");
    Objects.requireNonNull(candles, "candles");
    if (candles.isEmpty()) {
      throw new IllegalArgumentException("candles must not be empty");
    }
    Candle first = candles.getFirst();
    SimulationConfig config =
        new SimulationConfig(
            ticker,
            first.date(),
            candles.size(),
            1,
            0L,
            first.open(),
            new GeometricBrownianMotionModel().settings(0.0, 0.0));
    return new SimulationResult(id, config, List.of(new SimulatedPath(0, candles)), origin);
  }
}
