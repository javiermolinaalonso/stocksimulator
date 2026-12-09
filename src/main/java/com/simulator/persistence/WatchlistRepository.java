package com.simulator.persistence;

import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.persistence.sqlite.SqliteRealTickerStore;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class WatchlistRepository implements SimulationRepository {

  private final SimulationRepository session;
  private final SqliteRealTickerStore realTickers;

  public WatchlistRepository(SimulationRepository session, SqliteRealTickerStore realTickers) {
    this.session = session;
    this.realTickers = realTickers;
    realTickers.findAll().forEach(session::save);
  }

  @Override
  public void save(SimulationResult result) {
    if (result.origin() instanceof AssetOrigin.Imported) {
      realTickers.save(result);
    }
    session.save(result);
  }

  @Override
  public Optional<SimulationResult> findById(UUID id) {
    return session.findById(id);
  }

  @Override
  public List<SimulationResult> findAll() {
    return session.findAll();
  }
}
