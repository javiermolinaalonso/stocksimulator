package com.simulator.support;

import com.simulator.domain.port.RateCurveRepository;
import com.simulator.domain.rates.RatePoint;
import com.simulator.domain.rates.RateSeries;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class FakeRateCurveRepository implements RateCurveRepository {

  private record Key(LocalDate date, RateSeries series) implements Comparable<Key> {
    @Override
    public int compareTo(Key other) {
      return Comparator.comparing(Key::date).thenComparing(Key::series).compare(this, other);
    }
  }

  private final Map<Key, RatePoint> stored = new TreeMap<>();

  @Override
  public void saveAll(List<RatePoint> points) {
    points.forEach(point -> stored.put(new Key(point.date(), point.series()), point));
  }

  @Override
  public List<RatePoint> findAll() {
    return List.copyOf(stored.values());
  }
}
