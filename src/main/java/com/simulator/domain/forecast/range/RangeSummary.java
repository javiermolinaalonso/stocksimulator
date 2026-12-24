package com.simulator.domain.forecast.range;

import java.util.List;
import java.util.function.Predicate;

/** Recuentos y tamaños de un conjunto cualquiera de cortes: el total, un año o un tramo. */
public record RangeSummary(
    int cases,
    int independentWindows,
    int insideInner,
    int outerOnly,
    int below,
    int above,
    MissSizes missesBelow,
    MissSizes missesAbove,
    int touched,
    int touchedBelow,
    int touchedAbove,
    BandWidth innerWidth,
    BandWidth outerWidth) {

  public static RangeSummary of(List<RangeOutcome> outcomes, int horizon) {
    if (outcomes.isEmpty()) {
      throw new IllegalArgumentException("outcomes must not be empty");
    }
    MissSizes missesBelow = missSizes(outcomes, RangePosition.BELOW);
    MissSizes missesAbove = missSizes(outcomes, RangePosition.ABOVE);
    return new RangeSummary(
        outcomes.size(),
        independentWindows(outcomes, horizon),
        count(outcomes, o -> o.position() == RangePosition.INSIDE_INNER),
        count(outcomes, o -> o.position() == RangePosition.OUTER_ONLY),
        missesBelow.count(),
        missesAbove.count(),
        missesBelow,
        missesAbove,
        count(outcomes, o -> o.touchedBelow() || o.touchedAbove()),
        count(outcomes, RangeOutcome::touchedBelow),
        count(outcomes, RangeOutcome::touchedAbove),
        BandWidth.typical(outcomes, RangeOutcome::inner),
        BandWidth.typical(outcomes, RangeOutcome::outer));
  }

  private static int count(List<RangeOutcome> outcomes, Predicate<RangeOutcome> condition) {
    return (int) outcomes.stream().filter(condition).count();
  }

  private static MissSizes missSizes(List<RangeOutcome> outcomes, RangePosition side) {
    return MissSizes.of(
        outcomes.stream()
            .filter(o -> o.position() == side)
            .mapToDouble(RangeOutcome::missSize)
            .toArray());
  }

  // Un corte ocupa las sesiones (i, i + horizon]: tomar cada vez el primero que no pisa al último
  // contado da el máximo número de ventanas disjuntas, también si hay huecos.
  private static int independentWindows(List<RangeOutcome> outcomes, int horizon) {
    int[] indexes = outcomes.stream().mapToInt(RangeOutcome::cutIndex).sorted().toArray();
    int windows = 1;
    int counted = indexes[0];
    for (int index : indexes) {
      if (index - counted >= horizon) {
        windows++;
        counted = index;
      }
    }
    return windows;
  }
}
