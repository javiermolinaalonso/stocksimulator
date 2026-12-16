package com.simulator.domain.event;

import com.simulator.domain.option.ScheduledEventMove;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

// expectedMove es la desviación típica del log-retorno que aporta el evento, como fracción.
public record ScheduledEvent(
    UUID id, LocalDate date, ScheduledEventType type, double expectedMove) {

  public ScheduledEvent {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(type, "type");
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(expectedMove > 0 && expectedMove <= 1)) {
      throw new InvalidScheduledEventException(
          "expectedMove", "El salto esperado debe estar entre 0 (excluido) y 1: " + expectedMove);
    }
  }

  public ScheduledEventMove move() {
    return new ScheduledEventMove(date, expectedMove);
  }
}
