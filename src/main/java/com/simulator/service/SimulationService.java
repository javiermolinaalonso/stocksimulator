package com.simulator.service;

import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.service.exceptions.SimulationLimitExceededException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class SimulationService {

  private static final String TICKER_SUFFIX_FORMAT = "-%03d";

  private final Object tickerLock = new Object();
  private final SimulationEngine engine;
  private final SimulationRepository repository;
  private final IdGenerator idGenerator;
  private final SimulationProperties properties;

  public SimulationService(
      SimulationEngine engine,
      SimulationRepository repository,
      IdGenerator idGenerator,
      SimulationProperties properties) {
    this.engine = engine;
    this.repository = repository;
    this.idGenerator = idGenerator;
    this.properties = properties;
  }

  public SimulationResult simulate(SimulationConfig config) {
    if (config.paths() > properties.maxPaths()) {
      throw new SimulationLimitExceededException(
          "paths must be <= %d".formatted(properties.maxPaths()));
    }
    if (config.days() > properties.maxDays()) {
      throw new SimulationLimitExceededException(
          "days must be <= %d".formatted(properties.maxDays()));
    }
    SimulationResult simulated = engine.simulate(idGenerator.generate(), config);
    synchronized (tickerLock) {
      String ticker = nextAvailableTicker(config.ticker());
      SimulationConfig resolved = config.withTicker(ticker);
      SimulationResult result =
          ticker.equals(config.ticker())
              ? simulated
              : new SimulationResult(simulated.id(), resolved, simulated.paths());
      repository.save(result);
      return result;
    }
  }

  public SimulationResult findById(UUID id) {
    return repository.findById(id).orElseThrow(() -> new SimulationNotFoundException(id));
  }

  public List<SimulationResult> findAll() {
    List<SimulationResult> results = new ArrayList<>(repository.findAll());
    Collections.reverse(results);
    return List.copyOf(results);
  }

  private String nextAvailableTicker(String requested) {
    Set<String> used =
        repository.findAll().stream()
            .map(result -> result.config().ticker())
            .collect(Collectors.toSet());
    if (!used.contains(requested)) {
      return requested;
    }
    for (int suffix = 1; ; suffix++) {
      String candidate = requested + TICKER_SUFFIX_FORMAT.formatted(suffix);
      if (!used.contains(candidate)) {
        return candidate;
      }
    }
  }
}
