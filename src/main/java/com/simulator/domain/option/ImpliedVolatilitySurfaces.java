package com.simulator.domain.option;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.PathWithVolatility;
import com.simulator.domain.model.SimulationConfig;
import java.util.List;
import java.util.Objects;

public final class ImpliedVolatilitySurfaces {

  private static final double SQRT_TRADING_DAYS_PER_YEAR =
      Math.sqrt(GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR);

  private final PriceModels models;
  private final VolatilitySurfaceProfiles profiles;

  public ImpliedVolatilitySurfaces(PriceModels models, VolatilitySurfaceProfiles profiles) {
    this.models = Objects.requireNonNull(models, "models");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
  }

  // Sin estado ni caché: la superficie es función pura de la traza, y la traza se reproduce con la
  // semilla, así que una sesión da la misma superficie sea cual sea lo calculado antes.
  public ImpliedVolatilitySurface at(
      SimulationConfig config,
      PathWithVolatility path,
      int sessionIndex,
      List<ScheduledEventMove> events) {
    Objects.requireNonNull(config, "config");
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(events, "events");
    var candles = path.path().candles();
    if (sessionIndex < 0 || sessionIndex >= candles.size()) {
      throw new IllegalArgumentException(
          "sessionIndex must be in [0, " + candles.size() + "): " + sessionIndex);
    }
    // El pronóstico de la sesión i es σ(i+1 | i): la volatilidad que el mercado descuenta al cierre
    // de i, que es el instante de la superficie.
    double conditionalVolatility =
        path.forecastDailyLogVolatilities().get(sessionIndex) * SQRT_TRADING_DAYS_PER_YEAR;
    return new ImpliedVolatilitySurface(
        candles.get(sessionIndex).date(),
        conditionalVolatility,
        models.referenceAnnualVolatility(config.model()),
        profiles.parametersFor(config.model()),
        events);
  }
}
