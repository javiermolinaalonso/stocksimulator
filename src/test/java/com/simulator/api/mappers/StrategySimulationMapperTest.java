package com.simulator.api.mappers;

import static com.simulator.support.TestScenarioMetrics.FOUR;
import static com.simulator.support.TestScenarioMetrics.M1;
import static com.simulator.support.TestScenarioMetrics.M3;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.api.request.BacktestRequestDto;
import com.simulator.api.request.PriceModelRequestDto;
import com.simulator.api.request.StrategySimulationRequestDto;
import com.simulator.api.response.BacktestMetricsDto;
import com.simulator.api.response.BacktestResponseDto;
import com.simulator.api.response.CandleDto;
import com.simulator.api.response.DistributionDto;
import com.simulator.api.response.HistogramBinDto;
import com.simulator.api.response.IndicatorLineDto;
import com.simulator.api.response.StrategyScenarioDetailDto;
import com.simulator.api.response.StrategyScenarioDto;
import com.simulator.api.response.StrategySimulationResponseDto;
import com.simulator.api.response.StrategySimulationSummaryDto;
import com.simulator.domain.backtest.BacktestMetrics;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.ScenarioBacktest;
import com.simulator.domain.backtest.ScenarioOutcome;
import com.simulator.domain.backtest.StrategySimulationResult;
import com.simulator.domain.backtest.StrategySimulationSummary;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.support.TestBacktestResults;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StrategySimulationMapperTest {

  private static final double FINAL_PRICE = 100.0;
  private static final PriceModels MODELS = PriceModels.standard();
  private static final PriceModelSettings SETTINGS = MODELS.defaultSettings();

  // Resultado con una fila por métrica, en orden, con semilla SEED + índice como el servicio.
  private static StrategySimulationResponseDto map(List<BacktestMetrics> metrics) {
    List<ScenarioOutcome> scenarios =
        IntStream.range(0, metrics.size())
            .mapToObj(
                i -> new ScenarioOutcome(i, TestSimulations.SEED + i, FINAL_PRICE, metrics.get(i)))
            .toList();
    return map(scenarios, metrics);
  }

  private static StrategySimulationResponseDto map(
      List<ScenarioOutcome> scenarios, List<BacktestMetrics> summarized) {
    return StrategySimulationMapper.toResponse(
        new StrategySimulationResult(scenarios, StrategySimulationSummary.of(summarized)));
  }

  private static BacktestMetricsDto backtestMetricsOf(BacktestMetrics metrics) {
    return BacktestMapper.toResponse(
            TestSimulations.ID,
            0,
            "ma-crossover",
            TestBacktestResults.of(List.of(), metrics, List.of()))
        .metrics();
  }

  @Test
  void maps_summary_to_rounded_percentages() {
    StrategySimulationResponseDto dto = map(FOUR);
    StrategySimulationSummaryDto summary = dto.summary();

    assertThat(dto.scenarioCount()).isEqualTo(4);
    assertThat(summary.totalReturnPercent())
        .isEqualTo(new DistributionDto(6.25, 5.0, -4.25, 18.5, -5.0, 20.0));
    assertThat(summary.maxDrawdownPercent())
        .isEqualTo(new DistributionDto(6.25, 6.5, 0.75, 11.4, 12.0, 0.0));
    assertThat(summary.tradeCount()).isEqualTo(new DistributionDto(1.5, 1.5, 0.15, 2.85, 0.0, 3.0));
    assertThat(summary.winRatePercent())
        .isEqualTo(new DistributionDto(50.0, 50.0, 5.0, 95.0, 0.0, 100.0));
    assertThat(summary.profitablePercent()).isEqualTo(50.0);
  }

  @Test
  void maps_contribution_distributions() {
    StrategySimulationSummaryDto summary = map(FOUR).summary();

    assertThat(summary.contributedCapital())
        .isEqualTo(new DistributionDto(10000.0, 10000.0, 10000.0, 10000.0, 10000.0, 10000.0));
    assertThat(summary.finalCapital())
        .isEqualTo(new DistributionDto(10625.0, 10500.0, 9575.0, 11850.0, 9500.0, 12000.0));
    assertThat(summary.profit())
        .isEqualTo(new DistributionDto(625.0, 500.0, -425.0, 1850.0, -500.0, 2000.0));
    assertThat(summary.dcaReturnPercent())
        .isEqualTo(new DistributionDto(6.0, 3.5, -2.25, 17.75, -3.0, 20.0));
    assertThat(summary.dcaDifference())
        .isEqualTo(new DistributionDto(25.0, 150.0, -595.0, 470.0, -700.0, 500.0));
    assertThat(summary.uninvestedCash())
        .isEqualTo(new DistributionDto(4875.0, 4750.0, 0.0, 9925.0, 0.0, 10000.0));
    assertThat(summary.beatDcaPercent()).isEqualTo(50.0);
  }

  @Test
  void maps_dca_distributions() {
    StrategySimulationSummaryDto summary = map(FOUR).summary();

    assertThat(summary.dcaProfit())
        .isEqualTo(new DistributionDto(600.0, 350.0, -225.0, 1775.0, -300.0, 2000.0));
    assertThat(summary.dcaFinalCapital())
        .isEqualTo(new DistributionDto(10600.0, 10350.0, 9775.0, 11775.0, 9700.0, 12000.0));
    assertThat(summary.dcaMaxDrawdownPercent())
        .isEqualTo(new DistributionDto(8.75, 8.0, 4.3, 14.25, 15.0, 4.0));
    assertThat(summary.dcaTradeCount())
        .isEqualTo(new DistributionDto(1.0, 1.0, 1.0, 1.0, 1.0, 1.0));
    assertThat(summary.dcaWinRatePercent())
        .isEqualTo(new DistributionDto(75.0, 100.0, 15.0, 100.0, 0.0, 100.0));
  }

  @Test
  void single_scenario_statistics_equal_its_value() {
    StrategySimulationSummaryDto summary = map(List.of(M1)).summary();

    assertThat(summary.totalReturnPercent())
        .isEqualTo(new DistributionDto(10.0, 10.0, 10.0, 10.0, 10.0, 10.0));
    assertThat(summary.winRatePercent())
        .isEqualTo(new DistributionDto(50.0, 50.0, 50.0, 50.0, 50.0, 50.0));
    assertThat(summary.profitablePercent()).isEqualTo(100.0);
    assertThat(summary.dcaWinRatePercent())
        .isEqualTo(new DistributionDto(100.0, 100.0, 100.0, 100.0, 100.0, 100.0));
    assertThat(summary.dcaMaxDrawdownPercent())
        .isEqualTo(new DistributionDto(6.0, 6.0, 6.0, 6.0, 6.0, 6.0));
  }

  @Test
  void maps_histogram_edges_to_percent() {
    List<HistogramBinDto> histogram = map(FOUR).histogram();

    assertThat(histogram)
        .containsExactly(
            new HistogramBinDto(-5.0, 7.5, 2, 0), new HistogramBinDto(7.5, 20.0, 2, 2));
  }

  @Test
  void win_rate_is_null_without_trades() {
    StrategySimulationSummaryDto summary = map(List.of(M3)).summary();

    assertThat(summary.winRatePercent()).isNull();
    assertThat(summary.tradeCount()).isEqualTo(new DistributionDto(0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
    assertThat(summary.profitablePercent()).isZero();
  }

  @Test
  void maps_scenario_rows() {
    ScenarioOutcome withTrades = new ScenarioOutcome(2, 44L, 123.456789, M1);
    ScenarioOutcome withoutTrades = new ScenarioOutcome(3, 45L, 99.99995, M3);

    List<StrategyScenarioDto> rows =
        map(List.of(withTrades, withoutTrades), List.of(M1, M3)).scenarios();

    assertThat(rows).hasSize(2);
    StrategyScenarioDto first = rows.getFirst();
    assertThat(first.index()).isEqualTo(2);
    assertThat(first.seed()).isEqualTo(44L);
    assertThat(first.finalPrice()).isEqualTo(123.4568);
    assertThat(first.metrics()).isEqualTo(backtestMetricsOf(M1));
    assertThat(first.metrics().totalReturnPercent()).isEqualTo(10.0);
    assertThat(first.metrics().winRatePercent()).isEqualTo(50.0);
    StrategyScenarioDto second = rows.get(1);
    assertThat(second.index()).isEqualTo(3);
    assertThat(second.seed()).isEqualTo(45L);
    assertThat(second.finalPrice()).isEqualTo(100.0);
    assertThat(second.metrics()).isEqualTo(backtestMetricsOf(M3));
    assertThat(second.metrics().winRatePercent()).isNull();
  }

  @Test
  void keeps_scenario_order() {
    List<StrategyScenarioDto> rows = map(FOUR).scenarios();

    assertThat(rows).extracting(StrategyScenarioDto::index).containsExactly(0, 1, 2, 3);
    assertThat(rows).extracting(StrategyScenarioDto::seed).containsExactly(42L, 43L, 44L, 45L);
  }

  @Test
  void maps_scenario_detail() {
    Candle candle =
        new Candle(TestSimulations.START, 100.123456, 101.987654, 99.111111, 100.555555, 1_000L);
    Trade trade =
        new Trade(
            TestSimulations.START,
            100.123456,
            TestSimulations.START.plusDays(1),
            110.98766,
            99.87654321,
            10_000.0,
            11_084.444,
            true);
    IndicatorLine line = new IndicatorLine("SMA 7", Arrays.asList(null, 101.123456));
    BacktestResult backtest = TestBacktestResults.of(List.of(trade), M1, List.of(line));

    StrategyScenarioDetailDto dto =
        StrategySimulationMapper.toDetail(
            new ScenarioBacktest(2, 44L, List.of(candle), backtest), SETTINGS, MODELS);

    BacktestResponseDto expected =
        BacktestMapper.toResponse(TestSimulations.ID, 2, "ma-crossover", backtest);
    assertThat(dto.index()).isEqualTo(2);
    assertThat(dto.seed()).isEqualTo(44L);
    assertThat(dto.candles())
        .containsExactly(
            new CandleDto(TestSimulations.START, 100.1235, 101.9877, 99.1111, 100.5556, 1_000L));
    assertThat(dto.metrics()).isEqualTo(expected.metrics());
    assertThat(dto.trades()).isEqualTo(expected.trades()).hasSize(1);
    assertThat(dto.indicators())
        .isEqualTo(expected.indicators())
        .containsExactly(new IndicatorLineDto("SMA 7", Arrays.asList(null, 101.1235)));
  }

  @Test
  void maps_scenario_detail_without_trades() {
    List<Candle> candles = TestCandles.flat(3, 100.0);

    StrategyScenarioDetailDto dto =
        StrategySimulationMapper.toDetail(
            new ScenarioBacktest(0, 42L, candles, TestBacktestResults.of(List.of(), M3, List.of())),
            SETTINGS,
            MODELS);

    assertThat(dto.candles()).hasSize(3);
    assertThat(dto.metrics()).isEqualTo(backtestMetricsOf(M3));
    assertThat(dto.metrics().winRatePercent()).isNull();
    assertThat(dto.trades()).isEmpty();
    assertThat(dto.indicators()).isEmpty();
  }

  @Test
  void scenario_detail_includes_the_model_it_was_generated_with() {
    PriceModelSettings settings =
        MODELS.settings("gbm", Map.of("annualDrift", "0.05", "annualVolatility", "0.4"));

    StrategyScenarioDetailDto dto =
        StrategySimulationMapper.toDetail(
            new ScenarioBacktest(
                0,
                42L,
                TestCandles.flat(3, 100.0),
                TestBacktestResults.of(List.of(), M3, List.of())),
            settings,
            MODELS);

    assertThat(dto.model()).isEqualTo(PriceModelMapper.toGenerationModel(settings, MODELS));
    assertThat(dto.model().id()).isEqualTo("gbm");
    assertThat(dto.model().referenceVolatility()).isEqualTo(0.4);
  }

  private static StrategySimulationRequestDto requestWith(PriceModelRequestDto model) {
    return new StrategySimulationRequestDto(
        TestSimulations.START,
        60,
        5,
        7L,
        100.0,
        model,
        new BacktestRequestDto("ma-crossover", Map.of(), 10_000.0, 0.0, null));
  }

  @Test
  void a_model_without_parameters_gets_the_defaults() {
    SimulationConfig config =
        StrategySimulationMapper.toConfig(
            requestWith(new PriceModelRequestDto("gbm", null)), MODELS);

    assertThat(config.model()).isEqualTo(MODELS.settings("gbm", Map.of()));
  }

  @Test
  void an_unknown_model_is_rejected() {
    StrategySimulationRequestDto request = requestWith(new PriceModelRequestDto("foo", null));

    assertThatThrownBy(() -> StrategySimulationMapper.toConfig(request, MODELS))
        .isInstanceOf(UnknownPriceModelException.class);
  }

  @Test
  void builds_config_from_request() {
    Map<String, String> parameters = Map.of("annualDrift", "0.08", "annualVolatility", "0.25");
    StrategySimulationRequestDto request = requestWith(new PriceModelRequestDto("gbm", parameters));

    SimulationConfig config = StrategySimulationMapper.toConfig(request, MODELS);

    assertThat(config.startDate()).isEqualTo(TestSimulations.START);
    assertThat(config.days()).isEqualTo(60);
    assertThat(config.paths()).isEqualTo(5);
    assertThat(config.seed()).isEqualTo(7L);
    assertThat(config.initialPrice()).isEqualTo(100.0);
    assertThat(config.model()).isEqualTo(MODELS.settings("gbm", parameters));
  }
}
