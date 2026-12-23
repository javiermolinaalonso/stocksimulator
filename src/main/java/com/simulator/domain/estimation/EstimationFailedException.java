package com.simulator.domain.estimation;

public class EstimationFailedException extends RuntimeException {

  public EstimationFailedException() {
    super(
        "La estimación del modelo no converge con las sesiones disponibles."
            + " Prueba con otro periodo o con el modelo Browniano.");
  }
}
