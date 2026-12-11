package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.request.BacktestRequestDto;
import com.simulator.api.response.BacktestMetricsDto;
import com.simulator.api.response.BacktestResponseDto;
import com.simulator.api.response.IndicatorLineDto;
import com.simulator.api.response.TradeDto;
import com.simulator.domain.backtest.BacktestMetrics;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.support.TestSimulations;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BacktestMapperTest {

  private static final String STRATEGY_ID = "ma-crossover";
  private static final int PATH_INDEX = 1;

  // Rentabilidad 25,2475… % frente a un buy & hold 35 puntos mejor: ejercita redondeo y signo.
  private static final BacktestMetrics METRICS =
      new BacktestMetrics(
          10_000.0,
          12_524.752475,
          0.2524752475,
          0.6024752475,
          2,
          1,
          1.0 / 3.0,
          10_000.0,
          0.0,
          16_024.752475);

  private static final BacktestMetrics NO_TRADES =
      new BacktestMetrics(10_000.0, 10_000.0, 0.0, 0.1, 0, 0, 0.0, 10_000.0, 10_000.0, 11_000.0);

  private static final Trade WINNER =
      new Trade(
          TestSimulations.START,
          100.123456,
          TestSimulations.START.plusDays(10),
          110.98766,
          99.87654321,
          10_000.0,
          11_084.444,
          false);

  private static final Trade LOSER_CLOSED_AT_END =
      new Trade(
          TestSimulations.START.plusDays(20),
          50.0,
          TestSimulations.START.plusDays(30),
          45.0,
          10.0,
          500.0,
          450.0,
          true);

  private static BacktestResponseDto map(
      List<Trade> trades, BacktestMetrics metrics, List<IndicatorLine> indicators) {
    return BacktestMapper.toResponse(
        TestSimulations.ID,
        PATH_INDEX,
        STRATEGY_ID,
        new BacktestResult(trades, metrics, indicators));
  }

  @Test
  void echoes_simulation_scenario_and_strategy() {
    BacktestResponseDto dto = map(List.of(), NO_TRADES, List.of());

    assertThat(dto.simulationId()).isEqualTo(TestSimulations.ID);
    assertThat(dto.pathIndex()).isEqualTo(PATH_INDEX);
    assertThat(dto.strategyId()).isEqualTo(STRATEGY_ID);
  }

  @Test
  void converts_fractions_to_rounded_percentages() {
    BacktestMetricsDto metrics =
        map(List.of(WINNER, LOSER_CLOSED_AT_END), METRICS, List.of()).metrics();

    assertThat(metrics.initialCapital()).isEqualTo(10_000.0);
    assertThat(metrics.finalCapital()).isEqualTo(12_524.75);
    assertThat(metrics.totalReturnPercent()).isEqualTo(25.25);
    assertThat(metrics.buyAndHoldReturnPercent()).isEqualTo(60.25);
    assertThat(metrics.excessReturnPoints()).isEqualTo(-35.0);
    assertThat(metrics.tradeCount()).isEqualTo(2);
    assertThat(metrics.winningTrades()).isEqualTo(1);
    assertThat(metrics.winRatePercent()).isEqualTo(50.0);
    assertThat(metrics.maxDrawdownPercent()).isEqualTo(33.33);
  }

  @Test
  void maps_contribution_metrics() {
    BacktestMetrics contributed =
        new BacktestMetrics(
            10_000.0,
            12_524.752475,
            0.2524752475,
            0.6024752475,
            2,
            1,
            1.0 / 3.0,
            12_000.0,
            1_234.5678,
            12_600.004);

    BacktestMetricsDto metrics = map(List.of(), contributed, List.of()).metrics();

    assertThat(metrics.contributedCapital()).isEqualTo(12_000.0);
    assertThat(metrics.profit()).isEqualTo(524.75);
    assertThat(metrics.uninvestedCash()).isEqualTo(1_234.57);
    assertThat(metrics.dcaFinalCapital()).isEqualTo(12_600.0);
    assertThat(metrics.dcaReturnPercent()).isEqualTo(5.0);
    assertThat(metrics.dcaDifference()).isEqualTo(-75.25);
  }

  @Test
  void to_settings_defaults_a_missing_contribution_to_zero() {
    assertThat(BacktestMapper.toSettings(request(null)))
        .isEqualTo(new BacktestSettings(10_000.0, 0.1, 0.0));
    assertThat(BacktestMapper.toSettings(request(250.0)))
        .isEqualTo(new BacktestSettings(10_000.0, 0.1, 250.0));
  }

  private static BacktestRequestDto request(Double monthlyContribution) {
    return new BacktestRequestDto("ma-crossover", Map.of(), 10_000.0, 0.1, monthlyContribution);
  }

  @Test
  void win_rate_is_null_without_trades() {
    BacktestResponseDto dto = map(List.of(), NO_TRADES, List.of());

    assertThat(dto.metrics().tradeCount()).isZero();
    assertThat(dto.metrics().winRatePercent()).isNull();
    assertThat(dto.trades()).isEmpty();
  }

  @Test
  void maps_trade_fields() {
    List<TradeDto> trades = map(List.of(WINNER, LOSER_CLOSED_AT_END), METRICS, List.of()).trades();

    assertThat(trades)
        .containsExactly(
            new TradeDto(
                TestSimulations.START,
                100.1235,
                TestSimulations.START.plusDays(10),
                110.9877,
                99.876543,
                1084.44,
                10.84,
                false),
            new TradeDto(
                TestSimulations.START.plusDays(20),
                50.0,
                TestSimulations.START.plusDays(30),
                45.0,
                10.0,
                -50.0,
                -10.0,
                true));
  }

  @Test
  void keeps_nulls_in_indicator_values() {
    IndicatorLine line = new IndicatorLine("SMA 3", Arrays.asList(null, null, 101.123456, 102.0));

    List<IndicatorLineDto> indicators = map(List.of(), NO_TRADES, List.of(line)).indicators();

    assertThat(indicators).hasSize(1);
    assertThat(indicators.getFirst().label()).isEqualTo("SMA 3");
    assertThat(indicators.getFirst().values()).containsExactly(null, null, 101.1235, 102.0);
  }

  @Test
  void keeps_indicator_order() {
    List<IndicatorLine> lines =
        List.of(
            new IndicatorLine("EMA 21", List.of(1.0)), new IndicatorLine("EMA 7", List.of(2.0)));

    List<IndicatorLineDto> indicators = map(List.of(), NO_TRADES, lines).indicators();

    assertThat(indicators).extracting(IndicatorLineDto::label).containsExactly("EMA 21", "EMA 7");
  }
}
