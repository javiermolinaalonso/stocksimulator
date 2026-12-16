package com.simulator.domain.event;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionExpiryCalendar;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class BaseEventCalendar {

  private final EarningsCalendarParameters parameters;
  private final TradingCalendar calendar;
  private final OptionExpiryCalendar expiryCalendar;

  public BaseEventCalendar(
      EarningsCalendarParameters parameters,
      TradingCalendar calendar,
      OptionExpiryCalendar expiryCalendar) {
    this.parameters = Objects.requireNonNull(parameters, "parameters");
    this.calendar = Objects.requireNonNull(calendar, "calendar");
    this.expiryCalendar = Objects.requireNonNull(expiryCalendar, "expiryCalendar");
  }

  public EarningsCalendarParameters parameters() {
    return parameters;
  }

  public EventCalendar of(SimulationResult asset) {
    Objects.requireNonNull(asset, "asset");
    if (asset.origin() instanceof AssetOrigin.Imported || isIndex(asset)) {
      return EventCalendar.empty();
    }
    var sessions = sessions(asset);
    int offset = offsetOf(asset.id());
    var events = new ArrayList<ScheduledEvent>();
    for (int i = offset; i < sessions.size(); i += parameters.intervalSessions()) {
      var date = sessions.get(i);
      events.add(
          new ScheduledEvent(
              eventId(asset.id(), date),
              date,
              ScheduledEventType.EARNINGS,
              parameters.expectedMove()));
    }
    return new EventCalendar(events);
  }

  // Una simulación sin perfil cuenta como acción: es el tipo por defecto del simulador.
  private boolean isIndex(SimulationResult asset) {
    return asset
        .config()
        .model()
        .assetProfile()
        .map(parameters.indexProfileIds()::contains)
        .orElse(false);
  }

  // Se amplía más allá de la última vela hasta el último vencimiento listado para que una cadena
  // cercana al final de la serie vea también los resultados de sus vencimientos. Todos los
  // caminos comparten fechas, así que basta el primero.
  private List<LocalDate> sessions(SimulationResult asset) {
    var sessions =
        new ArrayList<>(asset.paths().getFirst().candles().stream().map(Candle::date).toList());
    var last = sessions.getLast();
    var end = expiryCalendar.expiries(last).getLast();
    while (last.isBefore(end)) {
      last = calendar.nextTradingDay(last);
      sessions.add(last);
    }
    return sessions;
  }

  // El desfase sale del id y no de la semilla de generación: el calendario no depende del
  // precio ni de los caminos.
  private int offsetOf(UUID id) {
    long mixed = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
    return (int) Math.floorMod(mixed, (long) parameters.intervalSessions());
  }

  // Id derivado del activo y la fecha para que el calendario base sea reproducible entre llamadas.
  private static UUID eventId(UUID assetId, LocalDate date) {
    var name = assetId + "/" + ScheduledEventType.EARNINGS + "/" + date;
    return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
  }
}
