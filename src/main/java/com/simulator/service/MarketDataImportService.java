package com.simulator.service;

import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.market.ImportedSeries;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.MarketSnapshotRepository;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class MarketDataImportService {

  private final MarketSnapshotRepository snapshots;
  private final SimulationService simulations;
  private final IdGenerator ids;

  public MarketDataImportService(
      MarketSnapshotRepository snapshots, SimulationService simulations, IdGenerator ids) {
    this.snapshots = snapshots;
    this.simulations = simulations;
    this.ids = ids;
  }

  public int importSnapshots(List<MarketSnapshot> toImport) {
    Objects.requireNonNull(toImport, "snapshots");
    toImport.forEach(snapshots::replace);
    return toImport.size();
  }

  // El símbolo hace de ticker y de nombre: así la comparación encuentra las velas por símbolo y
  // storeImported sustituye la copia anterior en lugar de añadir otra a la watchlist.
  public SimulationResult importCandles(String symbol, List<Candle> candles) {
    Objects.requireNonNull(symbol, "symbol");
    Objects.requireNonNull(candles, "candles");
    String normalized = symbol.strip().toUpperCase(Locale.ROOT);
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("symbol must not be blank");
    }
    return simulations.storeImported(
        ImportedSeries.toResult(
            ids.generate(),
            normalized,
            new AssetOrigin.Imported(normalized, normalized, null),
            candles));
  }
}
