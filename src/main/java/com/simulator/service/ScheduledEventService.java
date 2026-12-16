package com.simulator.service;

import com.simulator.domain.event.BaseEventCalendar;
import com.simulator.domain.event.EventCalendar;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.EventCalendarRepository;
import com.simulator.service.exceptions.ScheduledEventNotFoundException;
import java.time.LocalDate;
import java.util.UUID;

public class ScheduledEventService {

  private final Object lock = new Object();
  private final SimulationService simulations;
  private final EventCalendarRepository repository;
  private final BaseEventCalendar base;
  private final IdGenerator ids;

  public ScheduledEventService(
      SimulationService simulations,
      EventCalendarRepository repository,
      BaseEventCalendar base,
      IdGenerator ids) {
    this.simulations = simulations;
    this.repository = repository;
    this.base = base;
    this.ids = ids;
  }

  public EventCalendar calendar(UUID assetId) {
    return calendarOf(simulations.findById(assetId));
  }

  // Quien ya tiene el activo en la mano no lo busca otra vez en SimulationService.
  public EventCalendar calendarOf(SimulationResult asset) {
    return repository
        .findByAsset(asset.id())
        .map(EventCalendar::new)
        .orElseGet(() -> base.of(asset));
  }

  public double defaultExpectedMove() {
    return base.parameters().expectedMove();
  }

  public ScheduledEvent add(
      UUID assetId, LocalDate date, ScheduledEventType type, Double expectedMove) {
    synchronized (lock) {
      var asset = simulations.findById(assetId);
      var event = new ScheduledEvent(ids.generate(), date, type, moveOrDefault(expectedMove));
      store(asset, calendarOf(asset).with(event));
      return event;
    }
  }

  public ScheduledEvent update(
      UUID assetId, UUID eventId, LocalDate date, ScheduledEventType type, Double expectedMove) {
    synchronized (lock) {
      var asset = simulations.findById(assetId);
      var calendar = calendarOf(asset);
      requireEvent(calendar, eventId);
      var event = new ScheduledEvent(eventId, date, type, moveOrDefault(expectedMove));
      store(asset, calendar.replacing(event));
      return event;
    }
  }

  public void delete(UUID assetId, UUID eventId) {
    synchronized (lock) {
      var asset = simulations.findById(assetId);
      var calendar = calendarOf(asset);
      requireEvent(calendar, eventId);
      store(asset, calendar.without(eventId));
    }
  }

  private double moveOrDefault(Double expectedMove) {
    return expectedMove == null ? defaultExpectedMove() : expectedMove;
  }

  private static void requireEvent(EventCalendar calendar, UUID eventId) {
    if (calendar.find(eventId).isEmpty()) {
      throw new ScheduledEventNotFoundException(eventId);
    }
  }

  // Se guarda el calendario entero, también vacío: así borrar todos los eventos de una acción no
  // hace reaparecer el calendario base.
  private void store(SimulationResult asset, EventCalendar calendar) {
    repository.replace(asset.id(), asset.origin(), calendar.events());
  }
}
