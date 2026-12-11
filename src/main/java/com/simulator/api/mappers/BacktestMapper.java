package com.simulator.api.mappers;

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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public final class BacktestMapper {

  private static final int PRICE_SCALE = 4;
  private static final int MONEY_SCALE = 2;
  private static final int SHARES_SCALE = 6;
  static final int PERCENT_SCALE = 2;
  private static final double PERCENT = 100.0;

  private BacktestMapper() {}

  public static BacktestResponseDto toResponse(
      UUID simulationId, int pathIndex, String strategyId, BacktestResult result) {
    return new BacktestResponseDto(
        simulationId,
        pathIndex,
        strategyId,
        toMetrics(result.metrics()),
        result.trades().stream().map(BacktestMapper::toTrade).toList(),
        result.indicators().stream().map(BacktestMapper::toLine).toList());
  }

  static BacktestMetricsDto toMetrics(BacktestMetrics metrics) {
    return new BacktestMetricsDto(
        round(metrics.initialCapital(), MONEY_SCALE),
        round(metrics.finalCapital(), MONEY_SCALE),
        percent(metrics.totalReturn()),
        percent(metrics.buyAndHoldReturn()),
        round(metrics.excessReturnPoints(), PERCENT_SCALE),
        metrics.tradeCount(),
        metrics.winningTrades(),
        metrics.winRate().isPresent() ? percent(metrics.winRate().getAsDouble()) : null,
        percent(metrics.maxDrawdown()),
        money(metrics.contributedCapital()),
        money(metrics.profit()),
        money(metrics.uninvestedCash()),
        money(metrics.dcaFinalCapital()),
        percent(metrics.dcaReturn()),
        money(metrics.dcaDifference()));
  }

  public static BacktestSettings toSettings(BacktestRequestDto request) {
    double contribution =
        request.monthlyContribution() == null ? 0.0 : request.monthlyContribution();
    return new BacktestSettings(
        request.initialCapital(), request.commissionPercent(), contribution);
  }

  static double money(double value) {
    return round(value, MONEY_SCALE);
  }

  static TradeDto toTrade(Trade trade) {
    return new TradeDto(
        trade.entryDate(),
        round(trade.entryPrice(), PRICE_SCALE),
        trade.exitDate(),
        round(trade.exitPrice(), PRICE_SCALE),
        round(trade.shares(), SHARES_SCALE),
        round(trade.profit(), MONEY_SCALE),
        percent(trade.returnRate()),
        trade.closedAtEnd());
  }

  static IndicatorLineDto toLine(IndicatorLine line) {
    return new IndicatorLineDto(
        line.label(),
        line.values().stream()
            .map(value -> value == null ? null : round(value, PRICE_SCALE))
            .toList());
  }

  static double percent(double fraction) {
    return round(fraction * PERCENT, PERCENT_SCALE);
  }

  static double round(double value, int scale) {
    return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
  }
}
