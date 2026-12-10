package com.simulator.api.mappers;

import com.simulator.api.response.CorrelationPointDto;
import com.simulator.api.response.CorrelogramDto;
import com.simulator.api.response.MetricUnitDto;
import com.simulator.api.response.StatisticsBinDto;
import com.simulator.api.response.StatisticsHistogramDto;
import com.simulator.api.response.StatisticsMetricDto;
import com.simulator.api.response.StatisticsReportDto;
import com.simulator.api.response.StatisticsSectionDto;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.statistics.facts.FactSection;
import com.simulator.domain.statistics.facts.FrequencyBin;
import com.simulator.domain.statistics.facts.FrequencyHistogram;
import com.simulator.domain.statistics.facts.GapsAndVolume;
import com.simulator.domain.statistics.facts.LeverageEffect;
import com.simulator.domain.statistics.facts.ReturnDistribution;
import com.simulator.domain.statistics.facts.ReturnMemory;
import com.simulator.domain.statistics.facts.StylizedFacts;
import com.simulator.service.StatisticsReport;
import java.util.List;
import java.util.stream.IntStream;

public final class StatisticsMapper {

  private StatisticsMapper() {}

  public static StatisticsReportDto toResponse(StatisticsReport report) {
    SimulationResult simulation = report.simulation();
    StylizedFacts facts = report.facts();
    List<Candle> candles = simulation.paths().getFirst().candles();
    return new StatisticsReportDto(
        simulation.id(),
        simulation.config().ticker(),
        SimulationMapper.sourceOf(simulation.origin()),
        candles.getFirst().date(),
        candles.getLast().date(),
        candles.size(),
        facts.returns(),
        simulation.paths().size(),
        report.pathIndex(),
        facts.shortSample(),
        StylizedFacts.RELIABLE_RETURNS,
        facts.sections().stream().map(StatisticsMapper::toSection).toList());
  }

  private static StatisticsSectionDto toSection(FactSection section) {
    return switch (section) {
      case ReturnDistribution distribution ->
          new StatisticsSectionDto(
              "distribution",
              List.of(
                  metric("annualized-mean", MetricUnitDto.FRACTION, distribution.annualizedMean()),
                  metric(
                      "annualized-volatility",
                      MetricUnitDto.FRACTION,
                      distribution.annualizedVolatility()),
                  metric("skewness", MetricUnitDto.NUMBER, distribution.skewness()),
                  metric("kurtosis", MetricUnitDto.NUMBER, distribution.kurtosis()),
                  new StatisticsMetricDto(
                      "tail-share",
                      MetricUnitDto.FRACTION,
                      finite(distribution.tailShare()),
                      ReturnDistribution.NORMAL_TAIL_SHARE),
                  metric("worst-day", MetricUnitDto.FRACTION, distribution.worstDay()),
                  metric("best-day", MetricUnitDto.FRACTION, distribution.bestDay())),
              List.of(histogram("returns", distribution.histogram())),
              List.of());
      case ReturnMemory memory ->
          new StatisticsSectionDto(
              "memory",
              List.of(),
              List.of(),
              List.of(
                  correlogram("returns", memory.band(), memory.returnAutocorrelations()),
                  correlogram(
                      "absolute-returns", memory.band(), memory.absoluteAutocorrelations())));
      case LeverageEffect leverage ->
          new StatisticsSectionDto(
              "leverage",
              List.of(),
              List.of(),
              List.of(correlogram("leverage", Double.NaN, leverage.correlations())));
      case GapsAndVolume gaps ->
          new StatisticsSectionDto(
              "gaps-volume",
              List.of(
                  metric("gap-mean", MetricUnitDto.FRACTION, gaps.gapMean()),
                  metric(
                      "gap-standard-deviation",
                      MetricUnitDto.FRACTION,
                      gaps.gapStandardDeviation()),
                  metric("gap-kurtosis", MetricUnitDto.NUMBER, gaps.gapKurtosis()),
                  metric(
                      "volume-absolute-return-correlation",
                      MetricUnitDto.NUMBER,
                      gaps.volumeCorrelation())),
              List.of(histogram("gaps", gaps.gapHistogram())),
              List.of());
    };
  }

  private static StatisticsMetricDto metric(String id, MetricUnitDto unit, double value) {
    return new StatisticsMetricDto(id, unit, finite(value), null);
  }

  private static StatisticsHistogramDto histogram(String id, FrequencyHistogram histogram) {
    return new StatisticsHistogramDto(
        id, histogram.bins().stream().map(StatisticsMapper::toBin).toList());
  }

  private static StatisticsBinDto toBin(FrequencyBin bin) {
    return new StatisticsBinDto(bin.lower(), bin.upper(), bin.share(), finite(bin.normalShare()));
  }

  private static CorrelogramDto correlogram(String id, double band, List<Double> values) {
    return new CorrelogramDto(
        id,
        finite(band),
        IntStream.rangeClosed(1, values.size())
            .mapToObj(lag -> new CorrelationPointDto(lag, finite(values.get(lag - 1))))
            .toList());
  }

  // JSON no admite NaN: el contrato publica null donde el dominio no puede calcular el valor.
  private static Double finite(double value) {
    return Double.isFinite(value) ? value : null;
  }
}
