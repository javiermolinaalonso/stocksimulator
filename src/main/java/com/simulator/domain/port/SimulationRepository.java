package com.simulator.domain.port;

import com.simulator.domain.model.SimulationResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SimulationRepository {

  void save(SimulationResult result);

  Optional<SimulationResult> findById(UUID id);

  List<SimulationResult> findAll();
}
