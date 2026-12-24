package com.simulator.domain.forecast.range;

import static com.simulator.support.TestRangeOutcomes.endingAt;
import static com.simulator.support.TestRangeOutcomes.outcome;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import com.simulator.support.TestRangeOutcomes;
import java.time.LocalDate;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RangeValidationTest {

  private static final int HORIZON = 5;

  private static final RangeIntervals INTERVALS = new RangeIntervals(50, 90);

  private static RangeValidation validationOf(List<RangeOutcome> outcomes) {
    return RangeValidation.of(outcomes, INTERVALS, HORIZON);
  }

  private static List<RangeOutcome> withVolatilities(double... volatilities) {
    return IntStream.range(0, volatilities.length)
        .mapToObj(i -> outcome().index(i).volatility(volatilities[i]).build())
        .toList();
  }

  private static List<RangeOutcome> nineShuffledVolatilities() {
    return withVolatilities(0.5, 0.9, 0.1, 0.7, 0.3, 0.6, 0.2, 0.8, 0.4);
  }

  private static RangeSummary summaryOfVolatilitiesBetween(
      List<RangeOutcome> outcomes, double lowest, double highest) {
    return RangeSummary.of(
        outcomes.stream()
            .filter(o -> o.recentVolatility() >= lowest && o.recentVolatility() <= highest)
            .toList(),
        HORIZON);
  }

  // Posiciones, toques, años y volatilidades repartidos para que ningún recuento sea trivial.
  private static List<RangeOutcome> mixedOutcomes() {
    double[] finalCloses = {100, 93, 88, 113, 107, 85, 115, 96, 104, 80, 120, 100};
    return IntStream.range(0, finalCloses.length)
        .mapToObj(i -> {
          TestRangeOutcomes built =
              outcome()
                  .index(i)
                  .date(LocalDate.of(2022 + i % 3, 3, 1).plusDays(i))
                  .finalClose(finalCloses[i])
                  .volatility(0.05 * (1 + (i * 5) % finalCloses.length));
          return i % 4 == 0 ? built.extremes(85, 115).build() : built.build();
        })
        .toList();
  }

  @Test
  void keeps_the_intervals_and_summarises_every_outcome() {
    List<RangeOutcome> outcomes = mixedOutcomes();

    RangeValidation validation = validationOf(outcomes);

    assertThat(validation.intervals()).isEqualTo(INTERVALS);
    assertThat(validation.total()).isEqualTo(RangeSummary.of(outcomes, HORIZON));
  }

  @Test
  void groups_by_the_year_of_the_cut() {
    RangeOutcome late =
        outcome()
            .index(0)
            .date(LocalDate.of(2024, 12, 30))
            .expiry(LocalDate.of(2025, 1, 22))
            .finalClose(88)
            .build();
    RangeOutcome early = outcome().index(2).date(LocalDate.of(2025, 1, 2)).build();

    List<YearSummary> byYear = validationOf(List.of(early, late)).byYear();

    assertThat(byYear)
        .containsExactly(
            new YearSummary(2024, RangeSummary.of(List.of(late), HORIZON)),
            new YearSummary(2025, RangeSummary.of(List.of(early), HORIZON)));
  }

  @Test
  void splits_volatility_into_terciles() {
    List<RangeOutcome> outcomes = nineShuffledVolatilities();

    List<VolatilitySummary> byVolatility = validationOf(outcomes).byVolatility();

    assertThat(byVolatility)
        .containsExactly(
            new VolatilitySummary(
                VolatilityLevel.CALM, 0.1, 0.3, summaryOfVolatilitiesBetween(outcomes, 0.1, 0.3)),
            new VolatilitySummary(
                VolatilityLevel.NORMAL, 0.4, 0.6, summaryOfVolatilitiesBetween(outcomes, 0.4, 0.6)),
            new VolatilitySummary(
                VolatilityLevel.AGITATED,
                0.7,
                0.9,
                summaryOfVolatilitiesBetween(outcomes, 0.7, 0.9)));
  }

  @Test
  void terciles_depend_only_on_the_period() {
    List<RangeOutcome> withoutAgitated =
        nineShuffledVolatilities().stream().filter(o -> o.recentVolatility() < 0.7).toList();

    assertThat(validationOf(withoutAgitated).byVolatility())
        .extracting(VolatilitySummary::level, VolatilitySummary::lowest, VolatilitySummary::highest)
        .containsExactly(
            tuple(VolatilityLevel.CALM, 0.1, 0.2),
            tuple(VolatilityLevel.NORMAL, 0.3, 0.4),
            tuple(VolatilityLevel.AGITATED, 0.5, 0.6));
  }

  // Con cuatro valores los percentiles 1/3 y 2/3 caen exactamente sobre el segundo y el tercero.
  @Test
  void a_volatility_on_a_threshold_belongs_to_the_lower_level() {
    assertThat(validationOf(withVolatilities(0.4, 0.3, 0.2, 0.1)).byVolatility())
        .extracting(VolatilitySummary::level, VolatilitySummary::lowest, VolatilitySummary::highest)
        .containsExactly(
            tuple(VolatilityLevel.CALM, 0.1, 0.2),
            tuple(VolatilityLevel.NORMAL, 0.3, 0.3),
            tuple(VolatilityLevel.AGITATED, 0.4, 0.4));
  }

  @Test
  void equal_volatilities_are_all_calm() {
    List<RangeOutcome> outcomes = withVolatilities(0.2, 0.2, 0.2, 0.2);

    assertThat(validationOf(outcomes).byVolatility())
        .containsExactly(
            new VolatilitySummary(
                VolatilityLevel.CALM, 0.2, 0.2, RangeSummary.of(outcomes, HORIZON)));
  }

  @Test
  void omits_an_empty_level_between_two_others() {
    assertThat(validationOf(withVolatilities(0.1, 0.1, 0.9, 0.1, 0.1)).byVolatility())
        .extracting(VolatilitySummary::level, level -> level.summary().cases())
        .containsExactly(tuple(VolatilityLevel.CALM, 4), tuple(VolatilityLevel.AGITATED, 1));
  }

  @Test
  void every_breakdown_adds_up_to_the_total() {
    RangeValidation validation = validationOf(mixedOutcomes());

    assertAddsUp(
        validation.total(), validation.byYear().stream().map(YearSummary::summary).toList());
    assertAddsUp(
        validation.total(),
        validation.byVolatility().stream().map(VolatilitySummary::summary).toList());
  }

  @Test
  void outcomes_are_kept_in_order() {
    List<RangeOutcome> outcomes =
        List.of(
            outcome().index(2).volatility(0.9).build(),
            outcome().index(0).volatility(0.1).build(),
            outcome().index(1).volatility(0.5).build());

    assertThat(validationOf(outcomes).outcomes()).containsExactlyElementsOf(outcomes);
  }

  @Test
  void rejects_an_empty_list() {
    assertThatIllegalArgumentException().isThrownBy(() -> validationOf(List.of()));
  }

  // Un lado sin fallos deja NaN en sus tamaños: también así deben comparar iguales.
  @Test
  void same_outcomes_same_validation() {
    assertThat(validationOf(mixedOutcomes())).isEqualTo(validationOf(mixedOutcomes()));
    assertThat(validationOf(List.of(endingAt(100))))
        .isEqualTo(validationOf(List.of(endingAt(100))));
  }

  private static void assertAddsUp(RangeSummary total, List<RangeSummary> parts) {
    List<ToIntFunction<RangeSummary>> counts =
        List.of(
            RangeSummary::cases,
            RangeSummary::insideInner,
            RangeSummary::outerOnly,
            RangeSummary::below,
            RangeSummary::above,
            RangeSummary::touched,
            RangeSummary::touchedBelow,
            RangeSummary::touchedAbove);
    for (ToIntFunction<RangeSummary> count : counts) {
      assertThat(parts.stream().mapToInt(count).sum()).isEqualTo(count.applyAsInt(total));
    }
  }
}
