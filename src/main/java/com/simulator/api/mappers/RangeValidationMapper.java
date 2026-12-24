package com.simulator.api.mappers;

import static com.simulator.api.mappers.BacktestMapper.percent;
import static com.simulator.api.mappers.BacktestMapper.round;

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
import com.simulator.domain.forecast.range.BandWidth;
import com.simulator.domain.forecast.range.MissSizes;
import com.simulator.domain.forecast.range.RangeIntervals;
import com.simulator.domain.forecast.range.RangeOutcome;
import com.simulator.domain.forecast.range.RangePosition;
import com.simulator.domain.forecast.range.RangeSummary;
import com.simulator.domain.forecast.range.RangeValidation;
import com.simulator.domain.forecast.range.VolatilitySummary;
import com.simulator.domain.forecast.walkforward.Exclusions;
import com.simulator.domain.forecast.walkforward.WalkForwardPlan;
import com.simulator.service.RangeValidationReport;

public final class RangeValidationMapper {

  private static final int PRICE_SCALE = 4;

  private RangeValidationMapper() {}

  public static RangeValidationDto toResponse(RangeValidationReport report) {
    WalkForwardPlan plan = report.plan();
    RangeValidation validation = report.validation();
    RangeIntervals intervals = validation.intervals();
    return new RangeValidationDto(
        report.simulationId(),
        report.ticker(),
        report.pathIndex(),
        plan.from(),
        plan.to(),
        plan.method().id(),
        plan.horizon(),
        intervals.inner(),
        intervals.outer(),
        validation.outcomes().size(),
        toExclusions(report.exclusions()),
        toSummary(validation.total(), intervals),
        validation.byYear().stream()
            .map(year -> new RangeYearDto(year.year(), toSummary(year.summary(), intervals)))
            .toList(),
        validation.byVolatility().stream().map(level -> toVolatility(level, intervals)).toList(),
        validation.outcomes().stream().map(RangeValidationMapper::toDay).toList());
  }

  private static RangeExclusionsDto toExclusions(Exclusions exclusions) {
    return new RangeExclusionsDto(
        exclusions.insufficientHistory(),
        exclusions.insufficientFuture(),
        exclusions.estimationFailed());
  }

  private static RangeSummaryDto toSummary(RangeSummary summary, RangeIntervals intervals) {
    int cases = summary.cases();
    return new RangeSummaryDto(
        cases,
        summary.independentWindows(),
        toShare(summary.insideInner(), cases, intervals, RangePosition.INSIDE_INNER),
        toShare(summary.outerOnly(), cases, intervals, RangePosition.OUTER_ONLY),
        toShare(summary.below(), cases, intervals, RangePosition.BELOW),
        toShare(summary.above(), cases, intervals, RangePosition.ABOVE),
        toMisses(summary.missesBelow()),
        toMisses(summary.missesAbove()),
        new RangeTouchesDto(
            summary.touched(),
            share(summary.touched(), cases),
            summary.touchedBelow(),
            summary.touchedAbove()),
        toWidth(summary.innerWidth()),
        toWidth(summary.outerWidth()));
  }

  private static RangeShareDto toShare(
      int count, int cases, RangeIntervals intervals, RangePosition position) {
    return new RangeShareDto(
        count, share(count, cases), percent(intervals.expectedShare(position)));
  }

  private static double share(int count, int cases) {
    return percent((double) count / cases);
  }

  private static RangeMissesDto toMisses(MissSizes misses) {
    return new RangeMissesDto(
        misses.count(),
        percentOrNull(misses.median()),
        percentOrNull(misses.p90()),
        percentOrNull(misses.max()),
        misses.over1(),
        misses.over3(),
        misses.over5());
  }

  // El dominio marca con NaN el lado sin fallos; JSON no lo admite.
  private static Double percentOrNull(double fraction) {
    return Double.isNaN(fraction) ? null : percent(fraction);
  }

  private static RangeWidthDto toWidth(BandWidth width) {
    return new RangeWidthDto(percent(width.down()), percent(width.up()));
  }

  private static RangeVolatilityDto toVolatility(
      VolatilitySummary volatility, RangeIntervals intervals) {
    return new RangeVolatilityDto(
        RangeVolatilityLevelDto.valueOf(volatility.level().name()),
        percent(volatility.lowest()),
        percent(volatility.highest()),
        toSummary(volatility.summary(), intervals));
  }

  private static RangeDayDto toDay(RangeOutcome outcome) {
    double missSize = outcome.missSize();
    return new RangeDayDto(
        outcome.cutDate(),
        outcome.expiryDate(),
        price(outcome.cutClose()),
        price(outcome.inner().lower()),
        price(outcome.inner().upper()),
        price(outcome.outer().lower()),
        price(outcome.outer().upper()),
        price(outcome.finalClose()),
        price(outcome.lowest()),
        price(outcome.highest()),
        RangePositionDto.valueOf(outcome.position().name()),
        missSize > 0 ? percent(missSize) : null,
        outcome.touchedBelow() || outcome.touchedAbove(),
        percent(outcome.recentVolatility()));
  }

  private static double price(double value) {
    return round(value, PRICE_SCALE);
  }
}
