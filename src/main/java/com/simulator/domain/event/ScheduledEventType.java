package com.simulator.domain.event;

public enum ScheduledEventType {
  EARNINGS("resultados"),
  NEWS("noticia"),
  MACRO("macro"),
  CORPORATE("corporativo");

  private final String label;

  ScheduledEventType(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
