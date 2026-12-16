package com.simulator.persistence;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.port.EventCalendarRepository;
import com.simulator.persistence.sqlite.SqliteEventCalendarStore;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class EventCalendarStore implements EventCalendarRepository {

  private final SqliteEventCalendarStore imported;
  private final Map<UUID, List<ScheduledEvent>> calendars =
      Collections.synchronizedMap(new HashMap<>());

  public EventCalendarStore(SqliteEventCalendarStore imported) {
    this.imported = imported;
    imported.findAll().forEach((id, events) -> calendars.put(id, List.copyOf(events)));
  }

  @Override
  public Optional<List<ScheduledEvent>> findByAsset(UUID assetId) {
    return Optional.ofNullable(calendars.get(assetId));
  }

  @Override
  public void replace(UUID assetId, AssetOrigin origin, List<ScheduledEvent> events) {
    if (origin instanceof AssetOrigin.Imported) {
      imported.replace(assetId, events);
    }
    calendars.put(assetId, List.copyOf(events));
  }
}
