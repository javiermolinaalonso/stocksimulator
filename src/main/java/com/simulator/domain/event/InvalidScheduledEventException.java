package com.simulator.domain.event;

public class InvalidScheduledEventException extends RuntimeException {

  private final String field;

  public InvalidScheduledEventException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
