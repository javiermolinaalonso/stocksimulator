package com.simulator.domain.port;

import com.simulator.domain.calibration.MarketSnapshot;
import java.util.List;

public interface MarketSnapshotRepository {

  /** Sustituye la instantánea del mismo activo y fecha, con todos sus contratos. */
  void replace(MarketSnapshot snapshot);

  /** Ordenadas por activo y fecha. */
  List<MarketSnapshot> findAll();
}
