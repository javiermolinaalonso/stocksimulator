package com.simulator.service.exceptions;

public class ScenarioNotFoundException extends RuntimeException {

  public ScenarioNotFoundException(int pathIndex) {
    // El usuario ve los escenarios numerados desde 1; el índice del camino es base 0.
    super("No existe el escenario " + (pathIndex + 1) + " de este activo");
  }
}
