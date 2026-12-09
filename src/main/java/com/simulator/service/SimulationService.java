package com.simulator.service;

import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    properties.requireWithinLimits(config.paths(), config.days());
    SimulationResult simulated = engine.simulate(idGenerator.generate(), config);
    synchronized (tickerLock) {
      String ticker =
          nextAvailableTicker(config.ticker(), tickersOf(repository.findAll().stream()));
      SimulationConfig resolved = config.withTicker(ticker);
      SimulationResult result =
          ticker.equals(config.ticker())
              ? simulated
              : new SimulationResult(simulated.id(), resolved, simulated.paths());
      repository.save(result);
      return result;
    }
  }

  // Reutilizar el id de la copia anterior la sustituye en su sitio de la watchlist. Esa copia no
  // cuenta como nombre ocupado: si contara, cada reimportación añadiría un sufijo nuevo.
  public SimulationResult storeImported(SimulationResult imported) {
    if (!(imported.origin() instanceof AssetOrigin.Imported origin)) {
      throw new IllegalArgumentException("result origin must be imported");
    }
    synchronized (tickerLock) {
      List<SimulationResult> stored = repository.findAll();
      Predicate<SimulationResult> previousCopy = result -> isImportOf(result, origin.symbol());
      UUID id =
          stored.stream()
              .filter(previousCopy)
              .map(SimulationResult::id)
              .findFirst()
              .orElse(imported.id());
      String ticker =
          nextAvailableTicker(
              imported.config().ticker(), tickersOf(stored.stream().filter(previousCopy.negate())));
      SimulationResult result =
          new SimulationResult(id, imported.config().withTicker(ticker), imported.paths(), origin);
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

  // Un activo real se reconoce por el símbolo de la fuente y no por su ticker: el ticker puede
  // llevar sufijo y una acción generada puede llamarse igual sin ser su copia.
  private static boolean isImportOf(SimulationResult result, String symbol) {
    return switch (result.origin()) {
      case AssetOrigin.Imported imported -> imported.symbol().equals(symbol);
      case AssetOrigin.Simulated _ -> false;
    };
  }

  private static Set<String> tickersOf(Stream<SimulationResult> results) {
    return results.map(result -> result.config().ticker()).collect(Collectors.toSet());
  }

  private static String nextAvailableTicker(String requested, Set<String> used) {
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
