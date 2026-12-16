package com.simulator.support;

import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.port.MarketSnapshotRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class FakeMarketSnapshotRepository implements MarketSnapshotRepository {

  private record Key(String symbol, LocalDate date) implements Comparable<Key> {
    @Override
    public int compareTo(Key other) {
      return Comparator.comparing(Key::symbol).thenComparing(Key::date).compare(this, other);
    }
  }

  private final Map<Key, MarketSnapshot> stored = new TreeMap<>();

  @Override
  public void replace(MarketSnapshot snapshot) {
    stored.put(new Key(snapshot.symbol(), snapshot.date()), snapshot);
  }

  @Override
  public List<MarketSnapshot> findAll() {
    return List.copyOf(stored.values());
  }
}
