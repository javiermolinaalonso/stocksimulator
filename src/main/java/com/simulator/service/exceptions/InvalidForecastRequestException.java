package com.simulator.service.exceptions;

public class InvalidForecastRequestException extends RuntimeException {

  private final String parameter;

  public InvalidForecastRequestException(String parameter, String message) {
    super(message);
    this.parameter = parameter;
  }

  public String parameter() {
    return parameter;
  }
}
