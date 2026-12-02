package com.simulator.persistence;

import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.SimulationRepository;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class InMemorySimulationRepository implements SimulationRepository {

  private final Map<UUID, SimulationResult> results =
      Collections.synchronizedMap(new LinkedHashMap<>());

  @Override
  public void save(SimulationResult result) {
    results.put(result.id(), result);
  }

  @Override
  public Optional<SimulationResult> findById(UUID id) {
    return Optional.ofNullable(results.get(id));
  }

  @Override
  public List<SimulationResult> findAll() {
    synchronized (results) {
      return List.copyOf(results.values());
    }
  }
}
