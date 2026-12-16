package com.simulator.service.exceptions;

import java.util.UUID;

public class ScheduledEventNotFoundException extends RuntimeException {

  public ScheduledEventNotFoundException(UUID eventId) {
    super("No existe el evento %s en este activo.".formatted(eventId));
  }
}
