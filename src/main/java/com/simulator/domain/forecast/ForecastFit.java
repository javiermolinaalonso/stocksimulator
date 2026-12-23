package com.simulator.domain.forecast;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchProcess;
import com.simulator.domain.engine.PriceProcess;
import com.simulator.domain.estimation.GjrGarchEstimate;

public sealed interface ForecastFit {

  PriceProcess startPath();

  record Brownian(GeometricBrownianMotion process) implements ForecastFit {

    // Sin memoria: todos los caminos pueden compartir la instancia.
    @Override
    public PriceProcess startPath() {
      return process;
    }
  }

  record GjrGarch(GjrGarchEstimate estimate) implements ForecastFit {

    // Arranca en la varianza que deja el último rendimiento conocido, no en la de largo plazo.
    @Override
    public PriceProcess startPath() {
      return GjrGarchProcess.startingAt(estimate.parameters(), estimate.nextDailyVariance());
    }
  }
}
