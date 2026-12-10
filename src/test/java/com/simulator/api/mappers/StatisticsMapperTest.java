package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.simulator.api.response.AssetSourceDto;
import com.simulator.api.response.CorrelationPointDto;
import com.simulator.api.response.CorrelogramDto;
import com.simulator.api.response.MetricUnitDto;
import com.simulator.api.response.StatisticsBinDto;
import com.simulator.api.response.StatisticsHistogramDto;
import com.simulator.api.response.StatisticsMetricDto;
import com.simulator.api.response.StatisticsReportDto;
import com.simulator.api.response.StatisticsSectionDto;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.statistics.facts.FrequencyHistogram;
import com.simulator.domain.statistics.facts.GapsAndVolume;
import com.simulator.domain.statistics.facts.LeverageEffect;
import com.simulator.domain.statistics.facts.ReturnDistribution;
import com.simulator.domain.statistics.facts.ReturnMemory;
import com.simulator.domain.statistics.facts.StylizedFacts;
import com.simulator.service.StatisticsReport;
import com.simulator.support.TestCandles;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StatisticsMapperTest {

  private static final int PATHS = 2;
  private static final int DAYS = 60;
  private static final int RETURNS = DAYS - 1;
  private static final int PATH_INDEX = 1;

  private static final SimulationResult SIMULATION =
      TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(PATHS, DAYS));

  private static final StylizedFacts PATH_FACTS =
      StylizedFacts.of(List.of(SIMULATION.paths().get(PATH_INDEX).candles()));

  private static StatisticsReportDto pathReport() {
    return StatisticsMapper.toResponse(new StatisticsReport(SIMULATION, PATH_INDEX, PATH_FACTS));
  }

  private static StatisticsReportDto reportOf(List<Candle> candles) {
    SimulationResult imported = TestMarketData.imported(TestSimulations.ID, "AAPL", candles);
    return StatisticsMapper.toResponse(
        new StatisticsReport(imported, 0, StylizedFacts.of(List.of(candles))));
  }

  private static StatisticsSectionDto section(StatisticsReportDto report, String id) {
    return report.sections().stream()
        .filter(section -> section.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private static <T> T domainSection(Class<T> type) {
    return PATH_FACTS.sections().stream()
        .filter(type::isInstance)
        .map(type::cast)
        .findFirst()
        .orElseThrow();
  }

  // El contrato publica null donde el dominio deja NaN (CA-9); el resto de valores pasa tal cual.
  private static Double expected(double value) {
    return Double.isFinite(value) ? value : null;
  }

  private static List<StatisticsBinDto> expectedBins(FrequencyHistogram histogram) {
    return histogram.bins().stream()
        .map(bin ->
            new StatisticsBinDto(
                bin.lower(), bin.upper(), bin.share(), expected(bin.normalShare())))
        .toList();
  }

  private static List<CorrelationPointDto> expectedPoints(List<Double> values) {
    return IntStream.rangeClosed(1, values.size())
        .mapToObj(lag -> new CorrelationPointDto(lag, expected(values.get(lag - 1))))
        .toList();
  }

  @Test
  void header_of_a_simulated_path() {
    StatisticsReportDto report = pathReport();
    List<Candle> firstPath = SIMULATION.paths().getFirst().candles();

    assertThat(report.id()).isEqualTo(TestSimulations.ID);
    assertThat(report.ticker()).isEqualTo("ACME");
    assertThat(report.source()).isEqualTo(AssetSourceDto.SIMULATED);
    assertThat(report.firstDate()).isEqualTo(firstPath.getFirst().date());
    assertThat(report.lastDate()).isEqualTo(firstPath.getLast().date());
    assertThat(report.sessions()).isEqualTo(DAYS);
    assertThat(report.returns()).isEqualTo(RETURNS);
    assertThat(report.pathCount()).isEqualTo(PATHS);
    assertThat(report.pathIndex()).isEqualTo(PATH_INDEX);
    assertThat(report.shortSample()).isTrue();
    assertThat(report.reliableReturns()).isEqualTo(StylizedFacts.RELIABLE_RETURNS).isEqualTo(1260);
  }

  @Test
  void header_of_the_mean_report() {
    StylizedFacts mean =
        StylizedFacts.of(SIMULATION.paths().stream().map(SimulatedPath::candles).toList());

    StatisticsReportDto report =
        StatisticsMapper.toResponse(new StatisticsReport(SIMULATION, null, mean));

    assertThat(report.pathIndex()).isNull();
    assertThat(report.returns()).isEqualTo(RETURNS);
    assertThat(report.pathCount()).isEqualTo(PATHS);
  }

  @Test
  void source_of_an_imported_ticker() {
    StatisticsReportDto report = reportOf(TestMarketData.AAPL_CANDLES);

    assertThat(report.source()).isEqualTo(AssetSourceDto.TWELVE_DATA);
    assertThat(report.ticker()).isEqualTo("AAPL");
    assertThat(report.firstDate()).isEqualTo(TestMarketData.AAPL_CANDLES.getFirst().date());
    assertThat(report.lastDate()).isEqualTo(TestMarketData.AAPL_CANDLES.getLast().date());
    assertThat(report.sessions()).isEqualTo(4);
    assertThat(report.returns()).isEqualTo(3);
    assertThat(report.pathCount()).isEqualTo(1);
    assertThat(report.pathIndex()).isZero();
  }

  @Test
  void sections_in_contract_order() {
    assertThat(pathReport().sections())
        .extracting(StatisticsSectionDto::id)
        .containsExactly("distribution", "memory", "leverage", "gaps-volume");
  }

  @Test
  void distribution_section() {
    ReturnDistribution domain = domainSection(ReturnDistribution.class);

    StatisticsSectionDto section = section(pathReport(), "distribution");

    assertThat(section.metrics())
        .extracting(
            StatisticsMetricDto::id,
            StatisticsMetricDto::unit,
            StatisticsMetricDto::value,
            StatisticsMetricDto::reference)
        .containsExactly(
            tuple(
                "annualized-mean", MetricUnitDto.FRACTION, expected(domain.annualizedMean()), null),
            tuple(
                "annualized-volatility",
                MetricUnitDto.FRACTION,
                expected(domain.annualizedVolatility()),
                null),
            tuple("skewness", MetricUnitDto.NUMBER, expected(domain.skewness()), null),
            tuple("kurtosis", MetricUnitDto.NUMBER, expected(domain.kurtosis()), null),
            tuple(
                "tail-share",
                MetricUnitDto.FRACTION,
                expected(domain.tailShare()),
                ReturnDistribution.NORMAL_TAIL_SHARE),
            tuple("worst-day", MetricUnitDto.FRACTION, expected(domain.worstDay()), null),
            tuple("best-day", MetricUnitDto.FRACTION, expected(domain.bestDay()), null));
    assertThat(ReturnDistribution.NORMAL_TAIL_SHARE).isEqualTo(0.0026997960632601866);
    assertThat(section.histograms())
        .extracting(StatisticsHistogramDto::id)
        .containsExactly("returns");
    assertThat(section.histograms().getFirst().bins())
        .isNotEmpty()
        .containsExactlyElementsOf(expectedBins(domain.histogram()));
    assertThat(section.correlograms()).isEmpty();
  }

  @Test
  void memory_section() {
    ReturnMemory domain = domainSection(ReturnMemory.class);

    StatisticsSectionDto section = section(pathReport(), "memory");

    assertThat(section.metrics()).isEmpty();
    assertThat(section.histograms()).isEmpty();
    assertThat(section.correlograms())
        .extracting(CorrelogramDto::id)
        .containsExactly("returns", "absolute-returns");
    assertThat(section.correlograms())
        .allSatisfy(correlogram -> {
          assertThat(correlogram.band()).isEqualTo(ReturnMemory.BAND_Z / Math.sqrt(RETURNS));
          assertThat(correlogram.points())
              .extracting(CorrelationPointDto::lag)
              .containsExactlyElementsOf(IntStream.rangeClosed(1, 20).boxed().toList());
        });
    assertThat(section.correlograms().get(0).points())
        .containsExactlyElementsOf(expectedPoints(domain.returnAutocorrelations()));
    assertThat(section.correlograms().get(1).points())
        .containsExactlyElementsOf(expectedPoints(domain.absoluteAutocorrelations()));
  }

  @Test
  void leverage_section() {
    LeverageEffect domain = domainSection(LeverageEffect.class);

    StatisticsSectionDto section = section(pathReport(), "leverage");

    assertThat(section.metrics()).isEmpty();
    assertThat(section.histograms()).isEmpty();
    assertThat(section.correlograms()).extracting(CorrelogramDto::id).containsExactly("leverage");
    CorrelogramDto leverage = section.correlograms().getFirst();
    assertThat(leverage.band()).isNull();
    assertThat(leverage.points())
        .extracting(CorrelationPointDto::lag)
        .containsExactlyElementsOf(IntStream.rangeClosed(1, 10).boxed().toList());
    assertThat(leverage.points()).containsExactlyElementsOf(expectedPoints(domain.correlations()));
  }

  @Test
  void gaps_volume_section() {
    GapsAndVolume domain = domainSection(GapsAndVolume.class);

    StatisticsSectionDto section = section(pathReport(), "gaps-volume");

    assertThat(section.metrics())
        .extracting(
            StatisticsMetricDto::id,
            StatisticsMetricDto::unit,
            StatisticsMetricDto::value,
            StatisticsMetricDto::reference)
        .containsExactly(
            tuple("gap-mean", MetricUnitDto.FRACTION, expected(domain.gapMean()), null),
            tuple(
                "gap-standard-deviation",
                MetricUnitDto.FRACTION,
                expected(domain.gapStandardDeviation()),
                null),
            tuple("gap-kurtosis", MetricUnitDto.NUMBER, expected(domain.gapKurtosis()), null),
            tuple(
                "volume-absolute-return-correlation",
                MetricUnitDto.NUMBER,
                expected(domain.volumeCorrelation()),
                null));
    assertThat(section.histograms()).extracting(StatisticsHistogramDto::id).containsExactly("gaps");
    assertThat(section.histograms().getFirst().bins())
        .isNotEmpty()
        .containsExactlyElementsOf(expectedBins(domain.gapHistogram()));
    assertThat(section.correlograms()).isEmpty();
  }

  private static Double metricValue(StatisticsSectionDto section, String id) {
    return section.metrics().stream()
        .filter(metric -> metric.id().equals(id))
        .findFirst()
        .orElseThrow()
        .value();
  }

  private static List<StatisticsBinDto> allBins(StatisticsReportDto report) {
    return report.sections().stream()
        .flatMap(section -> section.histograms().stream())
        .flatMap(histogram -> histogram.bins().stream())
        .toList();
  }

  // Precio constante: rendimientos, gaps y volumen sin varianza, así que todo lo que divide por la
  // desviación es NaN en el dominio y null en la API (CA-9).
  @Test
  void not_computable_values_are_null_with_zero_volatility() {
    StatisticsReportDto report = reportOf(TestCandles.flat(30, 100.0));
    StatisticsSectionDto distribution = section(report, "distribution");

    assertThat(metricValue(distribution, "skewness")).isNull();
    assertThat(metricValue(distribution, "kurtosis")).isNull();
    assertThat(metricValue(distribution, "tail-share")).isNull();
    assertThat(metricValue(distribution, "annualized-volatility")).isZero();
    assertThat(allBins(report))
        .isNotEmpty()
        .allSatisfy(bin -> assertThat(bin.normalShare()).isNull());
    assertThat(section(report, "memory").correlograms())
        .flatExtracting(CorrelogramDto::points)
        .hasSize(40)
        .allSatisfy(point -> assertThat(point.value()).isNull());
    assertThat(metricValue(section(report, "gaps-volume"), "gap-kurtosis")).isNull();
    assertThat(metricValue(section(report, "gaps-volume"), "volume-absolute-return-correlation"))
        .isNull();
  }

  @Test
  void not_computable_values_are_null_with_a_single_candle() {
    StatisticsReportDto report = reportOf(TestCandles.flat(1, 100.0));

    assertThat(report.sessions()).isEqualTo(1);
    assertThat(report.returns()).isZero();
    assertThat(report.sections())
        .flatExtracting(StatisticsSectionDto::histograms)
        .hasSize(2)
        .allSatisfy(histogram -> assertThat(histogram.bins()).isEmpty());
    assertThat(report.sections())
        .flatExtracting(StatisticsSectionDto::correlograms)
        .allSatisfy(correlogram -> assertThat(correlogram.band()).isNull());
    assertThat(section(report, "distribution").metrics())
        .allSatisfy(metric -> assertThat(metric.value()).isNull());
  }
}
