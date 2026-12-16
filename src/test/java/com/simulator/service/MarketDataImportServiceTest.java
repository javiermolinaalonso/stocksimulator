package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionType;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.FakeMarketSnapshotRepository;
import com.simulator.support.TestCandles;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarketDataImportServiceTest {

  private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
  private static final LocalDate EXPIRY = LocalDate.of(2027, 1, 15);

  private final FakeMarketSnapshotRepository snapshots = new FakeMarketSnapshotRepository();
  private final IdGenerator ids = TestMarketData.sequentialIds();
  private final SimulationService simulations =
      new SimulationService(
          TestSimulations.engine(),
          new InMemorySimulationRepository(),
          ids,
          new SimulationProperties(100, 5040));
  private final MarketDataImportService importer =
      new MarketDataImportService(snapshots, simulations, ids);

  private static MarketSnapshot snapshot(String symbol, LocalDate date, double strike) {
    return new MarketSnapshot(
        symbol,
        date,
        100.0,
        0.01,
        List.of(new MarketOptionQuote(OptionType.CALL, strike, EXPIRY, 1.0, 1.2)));
  }

  private static List<Candle> candles(int sessions) {
    double[][] rows = new double[sessions][];
    for (int i = 0; i < sessions; i++) {
      rows[i] = new double[] {100 + i, 101 + i};
    }
    return TestCandles.of(rows);
  }

  @Test
  void imports_snapshots() {
    var spy = snapshot("SPY", DAY, 100);
    var qqq = snapshot("QQQ", DAY, 90);

    int count = importer.importSnapshots(List.of(spy, qqq));

    assertThat(count).isEqualTo(2);
    assertThat(snapshots.findAll()).containsExactly(qqq, spy);
  }

  @Test
  void reimporting_a_snapshot_replaces_it() {
    importer.importSnapshots(List.of(snapshot("SPY", DAY, 100)));
    var latest = snapshot("SPY", DAY, 105);

    importer.importSnapshots(List.of(latest));

    assertThat(snapshots.findAll()).containsExactly(latest);
  }

  @Test
  void imports_candles_as_a_real_ticker() {
    List<Candle> candles = candles(3);

    SimulationResult result = importer.importCandles("spy", candles);

    assertThat(result.origin()).isEqualTo(new AssetOrigin.Imported("SPY", "SPY", null));
    assertThat(result.config().ticker()).isEqualTo("SPY");
    assertThat(result.paths()).hasSize(1);
    assertThat(result.paths().getFirst().candles()).isEqualTo(candles);
    assertThat(simulations.findById(result.id())).isEqualTo(result);
  }

  @Test
  void reimporting_candles_keeps_the_id() {
    SimulationResult first = importer.importCandles("SPY", candles(3));

    SimulationResult second = importer.importCandles(" spy ", candles(5));

    assertThat(second.id()).isEqualTo(first.id());
    assertThat(second.paths().getFirst().candles()).isEqualTo(candles(5));
  }

  @Test
  void rejects_blank_symbol_or_empty_candles() {
    assertThatThrownBy(() -> importer.importCandles("  ", candles(2)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> importer.importCandles("SPY", List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_nulls() {
    assertThatThrownBy(() -> importer.importSnapshots(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> importer.importCandles(null, candles(2)))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> importer.importCandles("SPY", null))
        .isInstanceOf(NullPointerException.class);
  }
}
