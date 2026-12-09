package com.simulator.service.exceptions;

public class InvalidTickerImportException extends RuntimeException {

  private final String field;

  public InvalidTickerImportException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
