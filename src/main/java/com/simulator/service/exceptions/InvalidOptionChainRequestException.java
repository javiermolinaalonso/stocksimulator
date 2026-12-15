package com.simulator.service.exceptions;

public class InvalidOptionChainRequestException extends RuntimeException {

  private final String parameter;

  public InvalidOptionChainRequestException(String parameter, String message) {
    super(message);
    this.parameter = parameter;
  }

  public String parameter() {
    return parameter;
  }
}
