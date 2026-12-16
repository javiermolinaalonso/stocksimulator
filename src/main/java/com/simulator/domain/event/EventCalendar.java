package com.simulator.domain.event;

import com.simulator.domain.option.ScheduledEventMove;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public record EventCalendar(List<ScheduledEvent> events) {

  private static final Comparator<ScheduledEvent> ORDER =
      Comparator.comparing(ScheduledEvent::date)
          .thenComparing(ScheduledEvent::type)
          .thenComparing(ScheduledEvent::id);

  private record Slot(LocalDate date, ScheduledEventType type) {}

  public EventCalendar {
    events = events.stream().sorted(ORDER).toList();
    var ids = new HashSet<UUID>();
    var slots = new HashSet<Slot>();
    for (var event : events) {
      if (!ids.add(event.id())) {
        throw new IllegalArgumentException("Hay dos eventos con el mismo id: " + event.id());
      }
      if (!slots.add(new Slot(event.date(), event.type()))) {
        throw new InvalidScheduledEventException(
            "date", "Ya hay un evento de " + event.type().label() + " el " + event.date() + ".");
      }
    }
  }

  public static EventCalendar empty() {
    return new EventCalendar(List.of());
  }

  public Optional<ScheduledEvent> find(UUID id) {
    return events.stream().filter(event -> event.id().equals(id)).findFirst();
  }

  public EventCalendar with(ScheduledEvent event) {
    var all = new ArrayList<>(events);
    all.add(event);
    return new EventCalendar(all);
  }

  // Quitar primero el evento anterior permite que la edición conserve su propia fecha y tipo.
  public EventCalendar replacing(ScheduledEvent event) {
    return without(event.id()).with(event);
  }

  public EventCalendar without(UUID id) {
    var remaining = new ArrayList<>(events);
    if (!remaining.removeIf(event -> event.id().equals(id))) {
      throw new IllegalArgumentException("No hay ningún evento con el id " + id);
    }
    return new EventCalendar(remaining);
  }

  // No fusiona los eventos de un mismo día: la superficie de IV suma sus varianzas.
  public List<ScheduledEventMove> moves() {
    return events.stream().map(ScheduledEvent::move).toList();
  }
}
