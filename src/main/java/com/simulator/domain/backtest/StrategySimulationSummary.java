package com.simulator.domain.backtest;

import static com.simulator.domain.statistics.Orientation.HIGHER_IS_BETTER;
import static com.simulator.domain.statistics.Orientation.LOWER_IS_BETTER;

import com.simulator.domain.statistics.Distribution;
import com.simulator.domain.statistics.Histogram;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

public final class StrategySimulationSummary {

  private final int scenarioCount;
  private final Distribution totalReturn;
  private final Distribution maxDrawdown;
  private final Distribution tradeCount;
  // Anulable en vez de Optional (convención: Optional solo como retorno): null si ningún
  // escenario tiene operaciones (CA-8).
  private final Distribution winRate;
  private final double profitableShare;
  private final Distribution contributedCapital;
  private final Distribution finalCapital;
  private final Distribution profit;
  private final Distribution dcaReturn;
  private final Distribution dcaDifference;
  private final Distribution dcaProfit;
  private final Distribution dcaFinalCapital;
  private final Distribution dcaMaxDrawdown;
  private final Distribution dcaTradeCount;
  private final Distribution dcaWinRate;
  private final Distribution uninvestedCash;
  private final double beatDcaShare;
  private final Histogram returnHistogram;

  private StrategySimulationSummary(List<BacktestMetrics> scenarios) {
    List<Double> totalReturns = values(scenarios, BacktestMetrics::totalReturn);
    this.scenarioCount = scenarios.size();
    this.totalReturn = Distribution.of(totalReturns, HIGHER_IS_BETTER);
    this.maxDrawdown =
        Distribution.of(values(scenarios, BacktestMetrics::maxDrawdown), LOWER_IS_BETTER);
    // Métrica neutra: peor = mínimo y mejor = máximo por decisión del usuario (plan de #16).
    this.tradeCount =
        Distribution.of(values(scenarios, BacktestMetrics::tradeCount), HIGHER_IS_BETTER);
    this.winRate = winRateOrNull(scenarios);
    this.profitableShare = share(scenarios, metrics -> metrics.totalReturn() > 0);
    // Aportado y efectivo sin invertir son neutras: peor = mínimo y mejor = máximo, como
    // tradeCount.
    this.contributedCapital =
        Distribution.of(values(scenarios, BacktestMetrics::contributedCapital), HIGHER_IS_BETTER);
    this.finalCapital =
        Distribution.of(values(scenarios, BacktestMetrics::finalCapital), HIGHER_IS_BETTER);
    this.profit = Distribution.of(values(scenarios, BacktestMetrics::profit), HIGHER_IS_BETTER);
    this.dcaReturn =
        Distribution.of(values(scenarios, BacktestMetrics::dcaReturn), HIGHER_IS_BETTER);
    this.dcaDifference =
        Distribution.of(values(scenarios, BacktestMetrics::dcaDifference), HIGHER_IS_BETTER);
    this.dcaProfit =
        Distribution.of(values(scenarios, BacktestMetrics::dcaProfit), HIGHER_IS_BETTER);
    this.dcaFinalCapital =
        Distribution.of(values(scenarios, BacktestMetrics::dcaFinalCapital), HIGHER_IS_BETTER);
    this.dcaMaxDrawdown =
        Distribution.of(values(scenarios, BacktestMetrics::dcaMaxDrawdown), LOWER_IS_BETTER);
    // Neutra como tradeCount: peor = mínimo y mejor = máximo.
    this.dcaTradeCount =
        Distribution.of(values(scenarios, BacktestMetrics::dcaTradeCount), HIGHER_IS_BETTER);
    this.dcaWinRate =
        Distribution.of(values(scenarios, BacktestMetrics::dcaWinRate), HIGHER_IS_BETTER);
    this.uninvestedCash =
        Distribution.of(values(scenarios, BacktestMetrics::uninvestedCash), HIGHER_IS_BETTER);
    this.beatDcaShare = share(scenarios, metrics -> metrics.dcaDifference() > 0);
    this.returnHistogram = Histogram.of(totalReturns);
  }

  public static StrategySimulationSummary of(List<BacktestMetrics> scenarios) {
    if (scenarios.isEmpty()) {
      throw new IllegalArgumentException("scenarios must not be empty");
    }
    return new StrategySimulationSummary(scenarios);
  }

  private static List<Double> values(
      List<BacktestMetrics> scenarios, ToDoubleFunction<BacktestMetrics> metric) {
    return scenarios.stream().mapToDouble(metric).boxed().toList();
  }

  private static Distribution winRateOrNull(List<BacktestMetrics> scenarios) {
    List<Double> rates =
        scenarios.stream().flatMapToDouble(metrics -> metrics.winRate().stream()).boxed().toList();
    return rates.isEmpty() ? null : Distribution.of(rates, HIGHER_IS_BETTER);
  }

  private static double share(
      List<BacktestMetrics> scenarios, Predicate<BacktestMetrics> condition) {
    return (double) scenarios.stream().filter(condition).count() / scenarios.size();
  }

  public int scenarioCount() {
    return scenarioCount;
  }

  public Distribution totalReturn() {
    return totalReturn;
  }

  public Distribution maxDrawdown() {
    return maxDrawdown;
  }

  public Distribution tradeCount() {
    return tradeCount;
  }

  public Optional<Distribution> winRate() {
    return Optional.ofNullable(winRate);
  }

  public double profitableShare() {
    return profitableShare;
  }

  public Distribution contributedCapital() {
    return contributedCapital;
  }

  public Distribution finalCapital() {
    return finalCapital;
  }

  public Distribution profit() {
    return profit;
  }

  public Distribution dcaReturn() {
    return dcaReturn;
  }

  public Distribution dcaDifference() {
    return dcaDifference;
  }

  public Distribution dcaProfit() {
    return dcaProfit;
  }

  public Distribution dcaFinalCapital() {
    return dcaFinalCapital;
  }

  public Distribution dcaMaxDrawdown() {
    return dcaMaxDrawdown;
  }

  public Distribution dcaTradeCount() {
    return dcaTradeCount;
  }

  public Distribution dcaWinRate() {
    return dcaWinRate;
  }

  public Distribution uninvestedCash() {
    return uninvestedCash;
  }

  public double beatDcaShare() {
    return beatDcaShare;
  }

  public Histogram returnHistogram() {
    return returnHistogram;
  }
}
