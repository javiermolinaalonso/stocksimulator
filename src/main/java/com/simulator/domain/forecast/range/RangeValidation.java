package com.simulator.domain.forecast.range;

import com.simulator.domain.statistics.Distribution;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

public record RangeValidation(
    RangeIntervals intervals,
    RangeSummary total,
    List<YearSummary> byYear,
    List<VolatilitySummary> byVolatility,
    List<RangeOutcome> outcomes) {

  public static RangeValidation of(
      List<RangeOutcome> outcomes, RangeIntervals intervals, int horizon) {
    return new RangeValidation(
        intervals,
        RangeSummary.of(outcomes, horizon),
        byYear(outcomes, horizon),
        byVolatility(outcomes, horizon),
        List.copyOf(outcomes));
  }

  private static List<YearSummary> byYear(List<RangeOutcome> outcomes, int horizon) {
    return grouped(outcomes, o -> o.cutDate().getYear()).entrySet().stream()
        .map(year -> new YearSummary(year.getKey(), RangeSummary.of(year.getValue(), horizon)))
        .toList();
  }

  private static List<VolatilitySummary> byVolatility(List<RangeOutcome> outcomes, int horizon) {
    double[] sorted =
        outcomes.stream().mapToDouble(RangeOutcome::recentVolatility).sorted().toArray();
    double calmTop = Distribution.percentile(sorted, 1.0 / 3);
    double normalTop = Distribution.percentile(sorted, 2.0 / 3);
    return grouped(outcomes, o -> level(o.recentVolatility(), calmTop, normalTop))
        .entrySet()
        .stream()
        .map(level -> volatilitySummary(level.getKey(), level.getValue(), horizon))
        .toList();
  }

  private static VolatilityLevel level(double volatility, double calmTop, double normalTop) {
    if (volatility <= calmTop) {
      return VolatilityLevel.CALM;
    }
    return volatility <= normalTop ? VolatilityLevel.NORMAL : VolatilityLevel.AGITATED;
  }

  private static VolatilitySummary volatilitySummary(
      VolatilityLevel level, List<RangeOutcome> outcomes, int horizon) {
    DoubleSummaryStatistics observed =
        outcomes.stream().mapToDouble(RangeOutcome::recentVolatility).summaryStatistics();
    return new VolatilitySummary(
        level, observed.getMin(), observed.getMax(), RangeSummary.of(outcomes, horizon));
  }

  private static <K extends Comparable<? super K>> SortedMap<K, List<RangeOutcome>> grouped(
      List<RangeOutcome> outcomes, Function<RangeOutcome, K> key) {
    return outcomes.stream().collect(Collectors.groupingBy(key, TreeMap::new, Collectors.toList()));
  }
}
