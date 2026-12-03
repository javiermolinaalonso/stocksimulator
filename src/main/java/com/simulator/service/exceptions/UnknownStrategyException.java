package com.simulator.service.exceptions;

public class UnknownStrategyException extends RuntimeException {

  public UnknownStrategyException(String id) {
    super("No existe la estrategia «" + id + "»");
  }
}
