package com.simulator.api.mappers;

import static com.simulator.support.TestRangeOutcomes.endingAt;
import static com.simulator.support.TestRangeOutcomes.outcome;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.simulator.api.response.RangeDayDto;
import com.simulator.api.response.RangeExclusionsDto;
import com.simulator.api.response.RangeMissesDto;
import com.simulator.api.response.RangePositionDto;
import com.simulator.api.response.RangeShareDto;
import com.simulator.api.response.RangeSummaryDto;
import com.simulator.api.response.RangeTouchesDto;
import com.simulator.api.response.RangeValidationDto;
import com.simulator.api.response.RangeVolatilityDto;
import com.simulator.api.response.RangeVolatilityLevelDto;
import com.simulator.api.response.RangeWidthDto;
import com.simulator.api.response.RangeYearDto;
import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.range.RangeIntervals;
import com.simulator.domain.forecast.range.RangeOutcome;
import com.simulator.domain.forecast.range.RangeValidation;
import com.simulator.domain.forecast.walkforward.Exclusions;
import com.simulator.domain.forecast.walkforward.WalkForwardPlan;
import com.simulator.service.RangeValidationReport;
import com.simulator.support.TestRangeOutcomes;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RangeValidationMapperTest {

  private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000042");
  private static final LocalDate FROM = LocalDate.parse("2020-01-02");
  private static final LocalDate TO = LocalDate.parse("2024-12-31");
  private static final int HORIZON = 14;
  private static final RangeIntervals INTERVALS = new RangeIntervals(50, 90);
  private static final Exclusions NO_EXCLUSIONS = new Exclusions(0, 0, 0);

  private static RangeValidationDto map(Exclusions exclusions, List<RangeOutcome> outcomes) {
    WalkForwardPlan plan = new WalkForwardPlan(FROM, TO, ForecastMethod.GJR_GARCH_T, HORIZON);
    RangeValidation validation = RangeValidation.of(outcomes, INTERVALS, HORIZON);
    return RangeValidationMapper.toResponse(
        new RangeValidationReport(ID, "ACME", 1, plan, exclusions, validation));
  }

  private static RangeSummaryDto summaryOf(RangeOutcome... outcomes) {
    return map(NO_EXCLUSIONS, List.of(outcomes)).summary();
  }

  @Test
  void maps_the_request_and_the_exclusions() {
    RangeValidationDto dto =
        map(new Exclusions(3, 14, 2), List.of(endingAt(100), endingAt(101), endingAt(102)));

    assertThat(dto.simulationId()).isEqualTo(ID);
    assertThat(dto.ticker()).isEqualTo("ACME");
    assertThat(dto.pathIndex()).isEqualTo(1);
    assertThat(dto.from()).isEqualTo(FROM);
    assertThat(dto.to()).isEqualTo(TO);
    assertThat(dto.model()).isEqualTo("gjr-garch-t");
    assertThat(dto.horizon()).isEqualTo(HORIZON);
    assertThat(dto.inner()).isEqualTo(50);
    assertThat(dto.outer()).isEqualTo(90);
    assertThat(dto.evaluated()).isEqualTo(3);
    assertThat(dto.excluded()).isEqualTo(new RangeExclusionsDto(3, 14, 2));
  }

  @Test
  void shares_have_count_observed_and_expected_percent() {
    List<RangeOutcome> outcomes =
        Stream.of(
                Collections.nCopies(5, endingAt(100)),
                Collections.nCopies(2, endingAt(107)),
                Collections.nCopies(1, endingAt(85)),
                Collections.nCopies(2, endingAt(115)))
            .flatMap(List::stream)
            .toList();

    RangeSummaryDto summary = map(NO_EXCLUSIONS, outcomes).summary();

    assertThat(summary.cases()).isEqualTo(10);
    assertThat(summary.independentWindows()).isEqualTo(1);
    assertThat(summary.insideInner()).isEqualTo(new RangeShareDto(5, 50.0, 50.0));
    assertThat(summary.outerOnly()).isEqualTo(new RangeShareDto(2, 20.0, 40.0));
    assertThat(summary.below()).isEqualTo(new RangeShareDto(1, 10.0, 5.0));
    assertThat(summary.above()).isEqualTo(new RangeShareDto(2, 20.0, 5.0));
  }

  @Test
  void rounds_observed_shares_to_2_decimals() {
    RangeSummaryDto summary = summaryOf(endingAt(100), endingAt(100), endingAt(85));

    assertThat(summary.insideInner().percent()).isEqualTo(66.67);
    assertThat(summary.below().percent()).isEqualTo(33.33);
  }

  @Test
  void misses_are_percentages_and_null_when_there_are_none() {
    RangeSummaryDto summary = summaryOf(endingAt(89), endingAt(87), endingAt(84));

    assertThat(summary.missesBelow()).isEqualTo(new RangeMissesDto(3, 3.0, 5.4, 6.0, 2, 1, 1));
    assertThat(summary.missesAbove()).isEqualTo(new RangeMissesDto(0, null, null, null, 0, 0, 0));
  }

  @Test
  void misses_above_are_mapped_independently_of_the_side_below() {
    RangeSummaryDto summary = summaryOf(endingAt(113));

    assertThat(summary.missesAbove()).isEqualTo(new RangeMissesDto(1, 3.0, 3.0, 3.0, 1, 0, 0));
    assertThat(summary.missesBelow()).isEqualTo(new RangeMissesDto(0, null, null, null, 0, 0, 0));
  }

  @Test
  void maps_touches_and_widths() {
    RangeOutcome both = narrow().extremes(89, 111).build();
    RangeOutcome below = narrow().extremes(89, 101).build();
    RangeOutcome none = narrow().build();

    RangeSummaryDto summary = summaryOf(both, below, none);

    assertThat(summary.touches()).isEqualTo(new RangeTouchesDto(2, 66.67, 2, 1));
    assertThat(summary.innerWidth()).isEqualTo(new RangeWidthDto(1.6, 2.35));
    assertThat(summary.outerWidth()).isEqualTo(new RangeWidthDto(5.12, 5.2));
  }

  private static TestRangeOutcomes narrow() {
    return outcome().inner(98.4, 102.3456).outer(94.8766, 105.2);
  }

  @Test
  void maps_both_breakdowns() {
    List<RangeOutcome> outcomes =
        List.of(
            dated("2022-03-01", 0.40),
            dated("2020-03-02", 0.051234),
            dated("2020-03-03", 0.08),
            dated("2021-03-01", 0.123456),
            dated("2021-03-02", 0.15),
            dated("2021-03-03", 0.25));

    RangeValidationDto dto = map(NO_EXCLUSIONS, outcomes);

    assertThat(dto.byYear()).extracting(RangeYearDto::year).containsExactly(2020, 2021, 2022);
    assertThat(dto.byYear()).extracting(year -> year.summary().cases()).containsExactly(2, 3, 1);
    assertThat(dto.byVolatility())
        .extracting(
            RangeVolatilityDto::level,
            RangeVolatilityDto::lowestPercent,
            RangeVolatilityDto::highestPercent,
            level -> level.summary().cases())
        .containsExactly(
            tuple(RangeVolatilityLevelDto.CALM, 5.12, 8.0, 2),
            tuple(RangeVolatilityLevelDto.NORMAL, 12.35, 15.0, 2),
            tuple(RangeVolatilityLevelDto.AGITATED, 25.0, 40.0, 2));
  }

  @Test
  void a_breakdown_summary_has_the_same_content_as_the_total() {
    RangeValidationDto dto =
        map(NO_EXCLUSIONS, List.of(endingAt(100), endingAt(85), endingAt(107)));

    assertThat(dto.byYear())
        .singleElement()
        .extracting(RangeYearDto::summary)
        .isEqualTo(dto.summary());
    assertThat(dto.byVolatility())
        .singleElement()
        .extracting(RangeVolatilityDto::summary)
        .isEqualTo(dto.summary());
  }

  private static RangeOutcome dated(String date, double volatility) {
    return outcome().date(LocalDate.parse(date)).volatility(volatility).build();
  }

  @Test
  void maps_every_evaluated_day() {
    RangeOutcome missBelow =
        outcome()
            .index(0)
            .date(LocalDate.parse("2020-01-02"))
            .expiry(LocalDate.parse("2020-01-23"))
            .cutClose(100.123456)
            .inner(98.400049, 102.300051)
            .outer(94.900061, 105.200071)
            .finalClose(94.000012)
            .extremes(93.500088, 101.200099)
            .volatility(0.0987654)
            .build();
    RangeOutcome inside = outcome().index(1).finalClose(100).build();
    RangeOutcome outerOnly = outcome().index(2).finalClose(93).build();
    RangeOutcome missAbove = outcome().index(3).finalClose(113).build();

    List<RangeDayDto> days =
        map(NO_EXCLUSIONS, List.of(missBelow, inside, outerOnly, missAbove)).days();

    assertThat(days).hasSize(4);
    assertThat(days.getFirst())
        .isEqualTo(
            new RangeDayDto(
                LocalDate.parse("2020-01-02"),
                LocalDate.parse("2020-01-23"),
                100.1235,
                98.4,
                102.3001,
                94.9001,
                105.2001,
                94.0,
                93.5001,
                101.2001,
                RangePositionDto.BELOW,
                0.9,
                true,
                9.88));
    assertThat(days)
        .extracting(RangeDayDto::position)
        .containsExactly(
            RangePositionDto.BELOW,
            RangePositionDto.INSIDE_INNER,
            RangePositionDto.OUTER_ONLY,
            RangePositionDto.ABOVE);
    assertThat(days).extracting(RangeDayDto::missPercent).containsExactly(0.9, null, null, 3.0);
  }

  @Test
  void a_day_is_touched_when_either_side_was_crossed() {
    List<RangeDayDto> days =
        map(
                NO_EXCLUSIONS,
                List.of(
                    outcome().index(0).extremes(89, 101).build(),
                    outcome().index(1).extremes(99, 111).build(),
                    outcome().index(2).extremes(90, 110).build()))
            .days();

    assertThat(days).extracting(RangeDayDto::touched).containsExactly(true, true, false);
  }
}
