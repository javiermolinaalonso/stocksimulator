package com.simulator.domain.calibration;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

public record ComparisonSummary(
    ErrorStats overall,
    SortedMap<String, ErrorStats> bySymbol,
    SortedMap<Cell, ErrorStats> cells,
    Map<ExclusionReason, Integer> exclusions,
    Map<SnapshotStatus, Integer> snapshots,
    int snapshotsWithMarketDividend) {

  public record Cell(String symbol, TenorBucket tenor, MoneynessBucket moneyness)
      implements Comparable<Cell> {

    private static final Comparator<Cell> ORDER =
        Comparator.comparing(Cell::symbol)
            .thenComparing(Cell::tenor)
            .thenComparing(Cell::moneyness);

    @Override
    public int compareTo(Cell other) {
      return ORDER.compare(this, other);
    }
  }

  private record Located(String symbol, LocalDate date, ContractComparison comparison) {}

  // La suma en coma flotante depende del orden: se agrega siempre en orden canónico para que el
  // resumen sea idéntico, bit a bit, sea cual sea el orden en que llegan las instantáneas.
  private static final Comparator<Located> CANONICAL_ORDER =
      Comparator.comparing(Located::symbol)
          .thenComparing(Located::date)
          .thenComparing(located -> located.comparison().contract().expiry())
          .thenComparing(located -> located.comparison().contract().type())
          .thenComparingDouble(located -> located.comparison().contract().strike());

  public ComparisonSummary {
    bySymbol = Collections.unmodifiableSortedMap(new TreeMap<>(bySymbol));
    cells = Collections.unmodifiableSortedMap(new TreeMap<>(cells));
    exclusions = enumCopy(ExclusionReason.class, exclusions);
    snapshots = enumCopy(SnapshotStatus.class, snapshots);
  }

  public static ComparisonSummary of(List<SnapshotComparison> comparisons) {
    List<Located> located = new ArrayList<>();
    Map<ExclusionReason, Integer> exclusions = new EnumMap<>(ExclusionReason.class);
    for (ExclusionReason reason : ExclusionReason.values()) {
      exclusions.put(reason, 0);
    }
    Map<SnapshotStatus, Integer> snapshots = new EnumMap<>(SnapshotStatus.class);
    for (SnapshotStatus status : SnapshotStatus.values()) {
      snapshots.put(status, 0);
    }
    int withMarketDividend = 0;
    for (SnapshotComparison snapshot : comparisons) {
      snapshot
          .contracts()
          .forEach(
              contract -> located.add(new Located(snapshot.symbol(), snapshot.date(), contract)));
      snapshot
          .exclusions()
          .forEach((reason, count) -> exclusions.merge(reason, count, Integer::sum));
      snapshots.merge(snapshot.status(), 1, Integer::sum);
      if (snapshot.marketDividend()) {
        withMarketDividend++;
      }
    }
    located.sort(CANONICAL_ORDER);

    Map<String, List<ContractComparison>> bySymbol = new TreeMap<>();
    Map<Cell, List<ContractComparison>> cells = new TreeMap<>();
    List<ContractComparison> all = new ArrayList<>();
    for (Located item : located) {
      ContractComparison comparison = item.comparison();
      Cell cell =
          new Cell(item.symbol(), comparison.contract().tenor(), comparison.contract().moneyness());
      all.add(comparison);
      bySymbol.computeIfAbsent(item.symbol(), key -> new ArrayList<>()).add(comparison);
      cells.computeIfAbsent(cell, key -> new ArrayList<>()).add(comparison);
    }
    return new ComparisonSummary(
        ErrorStats.of(all),
        statsOf(bySymbol),
        statsOf(cells),
        exclusions,
        snapshots,
        withMarketDividend);
  }

  // new EnumMap<>(map) falla con un mapa vacío que no sea EnumMap; putAll no.
  private static <K extends Enum<K>> Map<K, Integer> enumCopy(Class<K> type, Map<K, Integer> map) {
    Map<K, Integer> copy = new EnumMap<>(type);
    copy.putAll(map);
    return Collections.unmodifiableMap(copy);
  }

  private static <K extends Comparable<K>> SortedMap<K, ErrorStats> statsOf(
      Map<K, List<ContractComparison>> groups) {
    SortedMap<K, ErrorStats> stats = new TreeMap<>();
    groups.forEach((key, group) -> stats.put(key, ErrorStats.of(group)));
    return stats;
  }
}
