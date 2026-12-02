package com.simulator.service.exceptions;

import java.util.UUID;

public class SimulationNotFoundException extends RuntimeException {

  public SimulationNotFoundException(UUID id) {
    super("simulation not found: " + id);
  }
}
