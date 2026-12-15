package com.simulator.domain.option;

import java.util.Objects;

final class OptionSpread {

  private final OptionSpreadParameters parameters;

  OptionSpread(OptionSpreadParameters parameters) {
    this.parameters = Objects.requireNonNull(parameters, "Los parámetros de la horquilla");
  }

  // El spot no se valida aquí: uno no finito produce una semihorquilla no finita y BidAsk la
  // rechaza, sin añadir otra copia de las validaciones de BlackScholes.
  BidAsk around(double mid, double spot, double otmDistance) {
    VolatilitySurfaceParameters.requireNonNegative(mid, "El mid");
    if (!Double.isFinite(otmDistance)) {
      throw new IllegalArgumentException("La distancia OTM debe ser finita: " + otmDistance);
    }
    // Los ITM no tienen pendiente: su horquilla relativa es la de ATM.
    double relativeHalfSpread =
        parameters.atTheMoneyHalfSpread()
            + parameters.otmHalfSpreadSlope() * Math.max(otmDistance, 0);
    double halfSpread =
        Math.max(spot * parameters.minimumHalfSpreadOfSpot(), mid * relativeHalfSpread);
    return new BidAsk(Math.max(0, mid - halfSpread), mid + halfSpread);
  }
}
