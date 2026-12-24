package com.simulator.domain.forecast.range;

import static com.simulator.support.TestRangeOutcomes.endingAt;
import static com.simulator.support.TestRangeOutcomes.outcome;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class RangeSummaryTest {

  // Solo absorbe el redondeo de dividir distancias por el cierre.
  private static final double ROUNDING = 1e-12;

  private static final int HORIZON = 5;

  private static RangeSummary summaryOf(RangeOutcome... outcomes) {
    return RangeSummary.of(List.of(outcomes), HORIZON);
  }

  private static List<RangeOutcome> endingAtEach(double... finalCloses) {
    return IntStream.range(0, finalCloses.length)
        .mapToObj(i -> outcome().index(i).finalClose(finalCloses[i]).build())
        .toList();
  }

  @Test
  void counts_every_position() {
    List<RangeOutcome> outcomes = endingAtEach(100, 96, 104, 95, 105, 93, 107, 88, 113, 115);

    RangeSummary summary = RangeSummary.of(outcomes, HORIZON);

    assertThat(summary.cases()).isEqualTo(10);
    assertThat(summary.insideInner()).isEqualTo(5);
    assertThat(summary.outerOnly()).isEqualTo(2);
    assertThat(summary.below()).isEqualTo(1);
    assertThat(summary.above()).isEqualTo(2);
  }

  @Test
  void separates_the_misses_of_each_side() {
    RangeSummary summary = summaryOf(endingAt(88), endingAt(113), endingAt(100));

    assertThat(summary.missesBelow().count()).isEqualTo(1);
    assertThat(summary.missesBelow().max()).isCloseTo(0.02, within(ROUNDING));
    assertThat(summary.missesAbove().count()).isEqualTo(1);
    assertThat(summary.missesAbove().max()).isCloseTo(0.03, within(ROUNDING));
  }

  @Test
  void a_side_without_misses_has_no_sizes() {
    RangeSummary summary = summaryOf(endingAt(88), endingAt(100));

    assertThat(summary.missesAbove().count()).isZero();
    assertThat(summary.missesAbove().median()).isNaN();
  }

  @Test
  void counts_touches_even_when_the_close_came_back() {
    RangeSummary summary = summaryOf(outcome().extremes(85, 115).build());

    assertThat(summary.insideInner()).isEqualTo(1);
    assertThat(summary.touched()).isEqualTo(1);
    assertThat(summary.touchedBelow()).isEqualTo(1);
    assertThat(summary.touchedAbove()).isEqualTo(1);
  }

  @Test
  void a_case_touching_both_sides_counts_once_in_the_total() {
    RangeSummary summary =
        summaryOf(
            outcome().extremes(85, 115).build(),
            outcome().index(1).extremes(85, 100).build(),
            outcome().index(2).extremes(100, 115).build(),
            outcome().index(3).build());

    assertThat(summary.touched()).isEqualTo(3);
    assertThat(summary.touchedBelow()).isEqualTo(2);
    assertThat(summary.touchedAbove()).isEqualTo(2);
  }

  @Test
  void typical_width_is_the_median_distance_from_the_cut_close() {
    RangeSummary summary =
        summaryOf(
            outcome().inner(95, 107).outer(90, 112).build(),
            outcome().index(1).inner(85, 120).outer(80, 130).build(),
            outcome().index(2).inner(98, 102).outer(95, 105).build());

    assertWidth(summary.innerWidth(), 0.05, 0.07);
    assertWidth(summary.outerWidth(), 0.10, 0.12);
  }

  @Test
  void width_is_relative_to_each_cut_close() {
    RangeSummary summary =
        summaryOf(outcome().cutClose(200).inner(190, 214).outer(180, 230).build());

    assertWidth(summary.innerWidth(), 0.05, 0.07);
    assertWidth(summary.outerWidth(), 0.10, 0.15);
  }

  @Test
  void width_is_negative_when_the_band_leaves_the_cut_close_behind() {
    RangeSummary summary = summaryOf(outcome().inner(102, 105).outer(101, 110).build());

    assertWidth(summary.innerWidth(), -0.02, 0.05);
    assertWidth(summary.outerWidth(), -0.01, 0.10);
  }

  static List<Arguments> windows() {
    return List.of(
        Arguments.of(IntStream.rangeClosed(100, 109).toArray(), 2),
        Arguments.of(IntStream.rangeClosed(100, 110).toArray(), 3),
        Arguments.of(new int[] {100, 103, 105, 200}, 3),
        Arguments.of(new int[] {100}, 1));
  }

  @ParameterizedTest
  @MethodSource("windows")
  void independent_windows_do_not_overlap(int[] cutIndexes, int expected) {
    List<RangeOutcome> outcomes =
        Arrays.stream(cutIndexes).mapToObj(i -> outcome().index(i).build()).toList();

    assertThat(RangeSummary.of(outcomes, HORIZON).independentWindows()).isEqualTo(expected);
  }

  @Test
  void input_order_does_not_change_the_summary() {
    double[] finalCloses = DoubleStream.iterate(80, c -> c + 3).limit(14).toArray();
    List<RangeOutcome> outcomes = endingAtEach(finalCloses);
    List<RangeOutcome> shuffled = new ArrayList<>(outcomes);
    // Intercambios que dejan el último índice en cabeza: contar ventanas en orden de llegada
    // daría otro resultado.
    Collections.reverse(shuffled);
    Collections.swap(shuffled, 2, 9);

    assertThat(RangeSummary.of(shuffled, HORIZON)).isEqualTo(RangeSummary.of(outcomes, HORIZON));
  }

  @Test
  void rejects_an_empty_list() {
    assertThatIllegalArgumentException().isThrownBy(() -> RangeSummary.of(List.of(), HORIZON));
  }

  private static void assertWidth(BandWidth width, double down, double up) {
    assertThat(width.down()).isCloseTo(down, within(ROUNDING));
    assertThat(width.up()).isCloseTo(up, within(ROUNDING));
  }
}
