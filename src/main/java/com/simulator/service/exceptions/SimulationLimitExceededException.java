package com.simulator.service.exceptions;

public class SimulationLimitExceededException extends RuntimeException {

  public SimulationLimitExceededException(String message) {
    super(message);
  }
}
