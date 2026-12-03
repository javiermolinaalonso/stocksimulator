package com.simulator.domain.strategy;

public class InvalidStrategyParameterException extends RuntimeException {

  private final String parameter;

  public InvalidStrategyParameterException(String parameter, String message) {
    super(message);
    this.parameter = parameter;
  }

  public String parameter() {
    return parameter;
  }
}
