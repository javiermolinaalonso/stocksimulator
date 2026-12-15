package com.simulator.domain.port;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.model.AssetOrigin;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventCalendarRepository {

  // Vacío: el calendario del activo nunca se ha editado y se usa el base. Una lista vacía: editado
  // y sin eventos.
  Optional<List<ScheduledEvent>> findByAsset(UUID assetId);

  // origin permite al adaptador llevar a disco solo los activos importados (ADR 0007): los
  // simulados viven en memoria, como el propio activo.
  void replace(UUID assetId, AssetOrigin origin, List<ScheduledEvent> events);
}
