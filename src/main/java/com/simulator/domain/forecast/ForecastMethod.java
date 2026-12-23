package com.simulator.domain.forecast;

import com.simulator.domain.engine.GeometricBrownianMotionModel;
import com.simulator.domain.engine.GjrGarchModel;
import com.simulator.domain.engine.PriceModel;
import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.estimation.GjrGarchEstimator;
import java.util.Arrays;

// El ordinal entra en la semilla del abanico: reordenar las constantes cambia las predicciones.
public enum ForecastMethod {
  GBM(new GeometricBrownianMotionModel(), 60),
  GJR_GARCH_T(new GjrGarchModel(), GjrGarchEstimator.MIN_SESSIONS);

  private final String id;
  private final int minimumSessions;

  ForecastMethod(PriceModel model, int minimumSessions) {
    this.id = model.descriptor().id();
    this.minimumSessions = minimumSessions;
  }

  public static ForecastMethod of(String id) {
    return Arrays.stream(values())
        .filter(method -> method.id.equals(id))
        .findFirst()
        .orElseThrow(() -> new UnknownPriceModelException(id));
  }

  public String id() {
    return id;
  }

  public int minimumSessions() {
    return minimumSessions;
  }
}
