package com.simulator.domain.backtest;

import static com.simulator.domain.statistics.Orientation.HIGHER_IS_BETTER;
import static com.simulator.domain.statistics.Orientation.LOWER_IS_BETTER;

import com.simulator.domain.statistics.Distribution;
import com.simulator.domain.statistics.Histogram;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

public final class StrategySimulationSummary {

  private final int scenarioCount;
  private final Distribution totalReturn;
  private final Distribution buyAndHoldReturn;
  private final Distribution excessReturnPoints;
  private final Distribution maxDrawdown;
  private final Distribution tradeCount;
  // Anulable en vez de Optional (convención: Optional solo como retorno): null si ningún
  // escenario tiene operaciones (CA-8).
  private final Distribution winRate;
  private final double profitableShare;
  private final double beatBuyAndHoldShare;
  private final Distribution contributedCapital;
  private final Distribution finalCapital;
  private final Distribution profit;
  private final Distribution dcaReturn;
  private final Distribution dcaDifference;
  private final Distribution uninvestedCash;
  private final double beatDcaShare;
  private final Histogram returnHistogram;

  private StrategySimulationSummary(List<BacktestMetrics> scenarios) {
    List<Double> totalReturns = values(scenarios, BacktestMetrics::totalReturn);
    this.scenarioCount = scenarios.size();
    this.totalReturn = Distribution.of(totalReturns, HIGHER_IS_BETTER);
    this.buyAndHoldReturn =
        Distribution.of(values(scenarios, BacktestMetrics::buyAndHoldReturn), HIGHER_IS_BETTER);
    this.excessReturnPoints =
        Distribution.of(values(scenarios, BacktestMetrics::excessReturnPoints), HIGHER_IS_BETTER);
    this.maxDrawdown =
        Distribution.of(values(scenarios, BacktestMetrics::maxDrawdown), LOWER_IS_BETTER);
    // Métrica neutra: peor = mínimo y mejor = máximo por decisión del usuario (plan de #16).
    this.tradeCount =
        Distribution.of(values(scenarios, BacktestMetrics::tradeCount), HIGHER_IS_BETTER);
    this.winRate = winRateOrNull(scenarios);
    this.profitableShare = share(scenarios, metrics -> metrics.totalReturn() > 0);
    this.beatBuyAndHoldShare = share(scenarios, metrics -> metrics.excessReturnPoints() > 0);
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

  public Distribution buyAndHoldReturn() {
    return buyAndHoldReturn;
  }

  public Distribution excessReturnPoints() {
    return excessReturnPoints;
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

  public double beatBuyAndHoldShare() {
    return beatBuyAndHoldShare;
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

  public Distribution uninvestedCash() {
    return uninvestedCash;
  }

  public double beatDcaShare() {
    return beatDcaShare;
  }

  public Histogram returnHistogram() {
    return returnHistogram;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof StrategySimulationSummary that && state().equals(that.state());
  }

  @Override
  public int hashCode() {
    return state().hashCode();
  }

  // Igualdad por valor para que dos ejecuciones con la misma semilla den resultados iguales
  // (CA-8). Arrays.asList admite el null de winRate y compara los double como un record.
  private List<Object> state() {
    return Arrays.asList(
        scenarioCount,
        totalReturn,
        buyAndHoldReturn,
        excessReturnPoints,
        maxDrawdown,
        tradeCount,
        winRate,
        profitableShare,
        beatBuyAndHoldShare,
        contributedCapital,
        finalCapital,
        profit,
        dcaReturn,
        dcaDifference,
        uninvestedCash,
        beatDcaShare,
        returnHistogram);
  }
}
