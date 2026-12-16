package com.simulator.support;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.port.EventCalendarRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class FakeEventCalendarRepository implements EventCalendarRepository {

  public record Replace(UUID assetId, AssetOrigin origin, List<ScheduledEvent> events) {}

  private final Map<UUID, List<ScheduledEvent>> stored = new HashMap<>();
  private final List<Replace> replaces = new ArrayList<>();

  @Override
  public Optional<List<ScheduledEvent>> findByAsset(UUID assetId) {
    return Optional.ofNullable(stored.get(assetId));
  }

  @Override
  public void replace(UUID assetId, AssetOrigin origin, List<ScheduledEvent> events) {
    var copy = List.copyOf(events);
    stored.put(assetId, copy);
    replaces.add(new Replace(assetId, origin, copy));
  }

  public List<Replace> replaces() {
    return List.copyOf(replaces);
  }

  public Replace lastReplace() {
    return replaces.getLast();
  }
}
