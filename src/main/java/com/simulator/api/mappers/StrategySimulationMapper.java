package com.simulator.api.mappers;

import com.simulator.api.request.StrategySimulationRequestDto;
import com.simulator.api.response.DistributionDto;
import com.simulator.api.response.HistogramBinDto;
import com.simulator.api.response.StrategyScenarioDetailDto;
import com.simulator.api.response.StrategyScenarioDto;
import com.simulator.api.response.StrategySimulationResponseDto;
import com.simulator.api.response.StrategySimulationSummaryDto;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.ScenarioBacktest;
import com.simulator.domain.backtest.ScenarioOutcome;
import com.simulator.domain.backtest.StrategySimulationResult;
import com.simulator.domain.backtest.StrategySimulationSummary;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.statistics.Distribution;
import com.simulator.domain.statistics.HistogramBin;
import java.util.function.DoubleUnaryOperator;

public final class StrategySimulationMapper {

  // SimulationConfig exige ticker; no se muestra ni se guarda.
  private static final String SCENARIO = "SCENARIO";
  private static final int PRICE_SCALE = 4;

  private StrategySimulationMapper() {}

  public static SimulationConfig toConfig(
      StrategySimulationRequestDto request, PriceModels models) {
    return new SimulationConfig(
        SCENARIO,
        request.startDate(),
        request.days(),
        request.paths(),
        request.seed(),
        request.initialPrice(),
        SimulationMapper.toSettings(request.model(), models));
  }

  public static StrategySimulationResponseDto toResponse(StrategySimulationResult result) {
    StrategySimulationSummary summary = result.summary();
    return new StrategySimulationResponseDto(
        summary.scenarioCount(),
        toSummary(summary),
        summary.returnHistogram().bins().stream().map(StrategySimulationMapper::toBin).toList(),
        result.scenarios().stream().map(StrategySimulationMapper::toScenario).toList());
  }

  public static StrategyScenarioDetailDto toDetail(
      ScenarioBacktest scenario, PriceModelSettings settings, PriceModels models) {
    BacktestResult backtest = scenario.backtest();
    return new StrategyScenarioDetailDto(
        scenario.index(),
        scenario.seed(),
        PriceModelMapper.toGenerationModel(settings, models),
        scenario.candles().stream().map(SimulationMapper::toCandle).toList(),
        BacktestMapper.toMetrics(backtest.metrics()),
        backtest.trades().stream().map(BacktestMapper::toTrade).toList(),
        backtest.indicators().stream().map(BacktestMapper::toLine).toList());
  }

  private static StrategySimulationSummaryDto toSummary(StrategySimulationSummary summary) {
    return new StrategySimulationSummaryDto(
        distribution(summary.totalReturn(), BacktestMapper::percent),
        distribution(summary.maxDrawdown(), BacktestMapper::percent),
        distribution(summary.tradeCount(), StrategySimulationMapper::rounded),
        summary.winRate().map(rate -> distribution(rate, BacktestMapper::percent)).orElse(null),
        BacktestMapper.percent(summary.profitableShare()),
        distribution(summary.contributedCapital(), BacktestMapper::money),
        distribution(summary.finalCapital(), BacktestMapper::money),
        distribution(summary.profit(), BacktestMapper::money),
        distribution(summary.dcaReturn(), BacktestMapper::percent),
        distribution(summary.dcaDifference(), BacktestMapper::money),
        distribution(summary.uninvestedCash(), BacktestMapper::money),
        BacktestMapper.percent(summary.beatDcaShare()),
        distribution(summary.dcaProfit(), BacktestMapper::money),
        distribution(summary.dcaFinalCapital(), BacktestMapper::money),
        distribution(summary.dcaMaxDrawdown(), BacktestMapper::percent),
        distribution(summary.dcaTradeCount(), StrategySimulationMapper::rounded),
        distribution(summary.dcaWinRate(), BacktestMapper::percent));
  }

  private static DistributionDto distribution(Distribution value, DoubleUnaryOperator scale) {
    return new DistributionDto(
        scale.applyAsDouble(value.mean()),
        scale.applyAsDouble(value.median()),
        scale.applyAsDouble(value.p5()),
        scale.applyAsDouble(value.p95()),
        scale.applyAsDouble(value.worst()),
        scale.applyAsDouble(value.best()));
  }

  private static double rounded(double value) {
    return BacktestMapper.round(value, BacktestMapper.PERCENT_SCALE);
  }

  private static HistogramBinDto toBin(HistogramBin bin) {
    return new HistogramBinDto(
        BacktestMapper.percent(bin.lower()),
        BacktestMapper.percent(bin.upper()),
        bin.count(),
        bin.positiveCount());
  }

  private static StrategyScenarioDto toScenario(ScenarioOutcome outcome) {
    return new StrategyScenarioDto(
        outcome.index(),
        outcome.seed(),
        BacktestMapper.round(outcome.finalPrice(), PRICE_SCALE),
        BacktestMapper.toMetrics(outcome.metrics()));
  }
}
