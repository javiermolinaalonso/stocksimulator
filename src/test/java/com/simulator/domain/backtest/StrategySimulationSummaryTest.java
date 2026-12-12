package com.simulator.domain.backtest;

import static com.simulator.support.TestScenarioMetrics.FOUR;
import static com.simulator.support.TestScenarioMetrics.M1;
import static com.simulator.support.TestScenarioMetrics.M2;
import static com.simulator.support.TestScenarioMetrics.M3;
import static com.simulator.support.TestScenarioMetrics.M4;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.simulator.domain.statistics.Distribution;
import com.simulator.domain.statistics.Histogram;
import com.simulator.domain.statistics.HistogramBin;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.assertj.core.data.Offset;
import org.assertj.core.util.DoubleComparator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StrategySimulationSummaryTest {

  // Los esperados son cálculos exactos a mano, pero en double 0.2 + 0.05 o (0.10 − 0.05)·100
  // arrastran errores de ~1e-15; los valores son como mucho del orden de 7, así que 1e-9 deja
  // margen de sobra sin ocultar un error real (el menor salto esperado es 0.0025).
  private static final double TOLERANCE = 1e-9;
  private static final Offset<Double> OFFSET = within(TOLERANCE);

  private static final StrategySimulationSummary SUMMARY = StrategySimulationSummary.of(FOUR);

  private static void assertDistribution(Distribution actual, Distribution expected) {
    assertThat(actual)
        .usingRecursiveComparison()
        .withComparatorForType(new DoubleComparator(TOLERANCE), Double.class)
        .isEqualTo(expected);
  }

  // Orden (mean, median, p5, p95, worst, best); n = 4, así que pos = 3·p: mediana en 1.5,
  // P5 en 0.15 y P95 en 2.85 sobre los valores ascendentes.
  static Stream<Arguments> fourScenarioDistributions() {
    return Stream.of(
        // [−0.05, 0, 0.10, 0.20]: suma 0.25; P5 = −0.05 + 0.15·0.05; P95 = 0.10 + 0.85·0.10.
        arguments(
            named("totalReturn", fn(StrategySimulationSummary::totalReturn)),
            new Distribution(0.0625, 0.05, -0.0425, 0.185, -0.05, 0.20)),
        // Menor es mejor: peor = máximo (0.12) y mejor = mínimo (0.0). [0, 0.05, 0.08, 0.12]:
        // suma 0.25; P5 = 0.15·0.05; P95 = 0.08 + 0.85·0.04.
        arguments(
            named("maxDrawdown", fn(StrategySimulationSummary::maxDrawdown)),
            new Distribution(0.0625, 0.065, 0.0075, 0.114, 0.12, 0.0)),
        // Métrica neutra; decisión del usuario: peor = mínimo y mejor = máximo. [0, 1, 2, 3].
        arguments(
            named("tradeCount", fn(StrategySimulationSummary::tradeCount)),
            new Distribution(1.5, 1.5, 0.15, 2.85, 0.0, 3.0)),
        // Solo m1, m2 y m4 tienen operaciones (CA-8): [0.0, 0.5, 1.0], n = 3, pos = 2·p;
        // P5 en 0.1 → 0.05; P95 en 1.9 → 0.5 + 0.9·0.5.
        arguments(
            named("winRate", fn(summary -> summary.winRate().orElseThrow())),
            new Distribution(0.5, 0.5, 0.05, 0.95, 0.0, 1.0)),
        // Sin aportaciones: aportado = capital inicial en los cuatro escenarios.
        arguments(
            named("contributedCapital", fn(StrategySimulationSummary::contributedCapital)),
            new Distribution(10_000.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0)),
        // [9500, 10000, 11000, 12000]: suma 42500; P5 = 9500 + 0.15·500; P95 = 11000 + 0.85·1000.
        arguments(
            named("finalCapital", fn(StrategySimulationSummary::finalCapital)),
            new Distribution(10_625.0, 10_500.0, 9_575.0, 11_850.0, 9_500.0, 12_000.0)),
        // Final − aportado = [−500, 0, 1000, 2000]: suma 2500; P5 = −500 + 0.15·500.
        arguments(
            named("profit", fn(StrategySimulationSummary::profit)),
            new Distribution(625.0, 500.0, -425.0, 1_850.0, -500.0, 2_000.0)),
        // [−0.03, 0.02, 0.05, 0.20]: suma 0.24; P5 = −0.03 + 0.15·0.05; P95 = 0.05 + 0.85·0.15.
        arguments(
            named("dcaReturn", fn(StrategySimulationSummary::dcaReturn)),
            new Distribution(0.06, 0.035, -0.0225, 0.1775, -0.03, 0.20)),
        // Final − DCA = [500, −700, 300, 0] → [−700, 0, 300, 500]: suma 100; P5 = −700 + 0.15·700;
        // P95 = 300 + 0.85·200.
        arguments(
            named("dcaDifference", fn(StrategySimulationSummary::dcaDifference)),
            new Distribution(25.0, 150.0, -595.0, 470.0, -700.0, 500.0)),
        // Métrica neutra: peor = mínimo y mejor = máximo. [0, 0, 9500, 10000]: suma 19500;
        // P95 = 9500 + 0.85·500.
        arguments(
            named("uninvestedCash", fn(StrategySimulationSummary::uninvestedCash)),
            new Distribution(4_875.0, 4_750.0, 0.0, 9_925.0, 0.0, 10_000.0)),
        // Final DCA − aportado = [−300, 200, 500, 2000]: suma 2400; mediana (200 + 500) / 2;
        // P5 = −300 + 0.15·500; P95 = 500 + 0.85·1500.
        arguments(
            named("dcaProfit", fn(StrategySimulationSummary::dcaProfit)),
            new Distribution(600.0, 350.0, -225.0, 1_775.0, -300.0, 2_000.0)),
        // [9700, 10200, 10500, 12000]: suma 42400; mediana (10200 + 10500) / 2;
        // P5 = 9700 + 0.15·500; P95 = 10500 + 0.85·1500.
        arguments(
            named("dcaFinalCapital", fn(StrategySimulationSummary::dcaFinalCapital)),
            new Distribution(10_600.0, 10_350.0, 9_775.0, 11_775.0, 9_700.0, 12_000.0)),
        // Menor es mejor: peor = máximo (0.15) y mejor = mínimo (0.04). [0.04, 0.06, 0.10, 0.15]:
        // suma 0.35; mediana (0.06 + 0.10) / 2; P5 = 0.04 + 0.15·0.02; P95 = 0.10 + 0.85·0.05.
        arguments(
            named("dcaMaxDrawdown", fn(StrategySimulationSummary::dcaMaxDrawdown)),
            new Distribution(0.0875, 0.08, 0.043, 0.1425, 0.15, 0.04)),
        // Métrica neutra: peor = mínimo y mejor = máximo. [1, 1, 1, 1]: todo vale 1.
        arguments(
            named("dcaTradeCount", fn(StrategySimulationSummary::dcaTradeCount)),
            new Distribution(1.0, 1.0, 1.0, 1.0, 1.0, 1.0)),
        // Compras ganadoras / compras = [0, 1, 1, 1]: suma 3; mediana 1; P5 = 0 + 0.15·1;
        // P95 = 1. Incluye m3 aunque no tenga operaciones de la estrategia.
        arguments(
            named("dcaWinRate", fn(StrategySimulationSummary::dcaWinRate)),
            new Distribution(0.75, 1.0, 0.15, 1.0, 0.0, 1.0)));
  }

  private static Function<StrategySimulationSummary, Distribution> fn(
      Function<StrategySimulationSummary, Distribution> accessor) {
    return accessor;
  }

  @ParameterizedTest
  @MethodSource("fourScenarioDistributions")
  void summarizes_four_scenarios(
      Function<StrategySimulationSummary, Distribution> metric, Distribution expected) {
    assertDistribution(metric.apply(SUMMARY), expected);
  }

  @Test
  void counts_every_scenario() {
    assertThat(SUMMARY.scenarioCount()).isEqualTo(4);
  }

  @Test
  void profitable_share_counts_only_positive_returns() {
    // m1 (+10 %) y m4 (+20 %); m3 con rentabilidad 0 no cuenta como beneficio: 2 / 4.
    assertThat(SUMMARY.profitableShare()).isCloseTo(0.5, OFFSET);
  }

  @Test
  void beat_dca_share_counts_only_positive_difference() {
    // m1 (+500) y m3 (+300); m2 (−700) no y el empate de m4 (0) tampoco: 2 / 4.
    assertThat(SUMMARY.beatDcaShare()).isCloseTo(0.5, OFFSET);
  }

  @Test
  void a_tie_with_dca_does_not_count_as_beating_it() {
    assertThat(StrategySimulationSummary.of(List.of(M4)).beatDcaShare()).isZero();
  }

  @Test
  void histogram_splits_total_returns_into_equal_width_bins() {
    // n = 4 → k = 2; rango [−0.05, 0.20], ancho 0.125, borde interior 0.075.
    // [−0.05, 0.075) = {−0.05, 0} sin beneficio; [0.075, 0.20] = {0.10, 0.20} con beneficio.
    List<HistogramBin> bins = SUMMARY.returnHistogram().bins();

    assertThat(bins).hasSize(2);
    assertThat(bins.get(0).lower()).isCloseTo(-0.05, OFFSET);
    assertThat(bins.get(0).upper()).isCloseTo(0.075, OFFSET);
    assertThat(bins.get(1).lower()).isCloseTo(0.075, OFFSET);
    assertThat(bins.get(1).upper()).isCloseTo(0.20, OFFSET);
    assertThat(bins).extracting(HistogramBin::count).containsExactly(2, 2);
    assertThat(bins).extracting(HistogramBin::positiveCount).containsExactly(0, 2);
  }

  @Test
  void dca_win_rate_counts_scenarios_without_strategy_trades() {
    // m3 no tiene operaciones de la estrategia (su winRate queda fuera, n = 3: media 1.5 / 3 =
    // 0.5) pero su DCA sí cuenta: media 3 / 4 = 0.75 y no 2 / 3.
    assertThat(SUMMARY.winRate().orElseThrow().mean()).isCloseTo(0.5, OFFSET);
    assertThat(SUMMARY.dcaWinRate().mean()).isCloseTo(0.75, OFFSET);
  }

  @Test
  void dca_distributions_of_a_single_scenario_equal_its_value() {
    // m1: DCA 10 500 sobre 10 000 aportados → ganancia 500; drawdown 0.06; 1 compra ganadora.
    StrategySimulationSummary summary = StrategySimulationSummary.of(List.of(M1));

    assertThat(summary.dcaProfit()).isEqualTo(new Distribution(500, 500, 500, 500, 500, 500));
    assertThat(summary.dcaFinalCapital())
        .isEqualTo(new Distribution(10_500, 10_500, 10_500, 10_500, 10_500, 10_500));
    assertThat(summary.dcaMaxDrawdown())
        .isEqualTo(new Distribution(0.06, 0.06, 0.06, 0.06, 0.06, 0.06));
    assertThat(summary.dcaTradeCount()).isEqualTo(new Distribution(1, 1, 1, 1, 1, 1));
    assertThat(summary.dcaWinRate()).isEqualTo(new Distribution(1, 1, 1, 1, 1, 1));
  }

  @Test
  void win_rate_is_empty_when_no_scenario_has_trades() {
    assertThat(StrategySimulationSummary.of(List.of(M3, M3)).winRate()).isEmpty();
  }

  @Test
  void scenario_without_trades_has_zero_return_and_no_win_rate() {
    // m3: rentabilidad 0 (no es beneficio) pero 10 000 > 9 700 del DCA, así que sí lo bate.
    StrategySimulationSummary summary = StrategySimulationSummary.of(List.of(M3));

    assertThat(summary.winRate()).isEmpty();
    assertThat(summary.profitableShare()).isZero();
    assertThat(summary.beatDcaShare()).isEqualTo(1.0);
  }

  @Test
  void single_scenario_gives_its_own_values() {
    // Con n = 1 la media es min + 0 / 1 y todo percentil cae en la posición 0: exacto (CA-7).
    StrategySimulationSummary summary = StrategySimulationSummary.of(List.of(M1));

    assertThat(summary.scenarioCount()).isEqualTo(1);
    assertThat(summary.totalReturn())
        .isEqualTo(new Distribution(0.10, 0.10, 0.10, 0.10, 0.10, 0.10));
    assertThat(summary.winRate()).contains(new Distribution(0.5, 0.5, 0.5, 0.5, 0.5, 0.5));
    assertThat(summary.profitableShare()).isEqualTo(1.0);
    assertThat(summary.beatDcaShare()).isEqualTo(1.0);
    assertThat(summary.returnHistogram())
        .isEqualTo(new Histogram(List.of(new HistogramBin(0.10, 0.10, 1, 1))));
  }

  static Stream<List<BacktestMetrics>> reorderedScenarios() {
    return Stream.of(List.of(M4, M3, M2, M1), List.of(M3, M1, M4, M2), List.of(M2, M4, M1, M3));
  }

  @ParameterizedTest
  @MethodSource("reorderedScenarios")
  void does_not_depend_on_scenario_order(List<BacktestMetrics> reordered) {
    StrategySimulationSummary summary = StrategySimulationSummary.of(reordered);

    // Sin tolerancia: las estadísticas se calculan sobre valores ordenados (bit a bit).
    assertThat(summary.scenarioCount()).isEqualTo(SUMMARY.scenarioCount());
    assertThat(summary.totalReturn()).isEqualTo(SUMMARY.totalReturn());
    assertThat(summary.maxDrawdown()).isEqualTo(SUMMARY.maxDrawdown());
    assertThat(summary.tradeCount()).isEqualTo(SUMMARY.tradeCount());
    assertThat(summary.winRate()).isEqualTo(SUMMARY.winRate());
    assertThat(summary.profitableShare()).isEqualTo(SUMMARY.profitableShare());
    assertThat(summary.contributedCapital()).isEqualTo(SUMMARY.contributedCapital());
    assertThat(summary.finalCapital()).isEqualTo(SUMMARY.finalCapital());
    assertThat(summary.profit()).isEqualTo(SUMMARY.profit());
    assertThat(summary.dcaReturn()).isEqualTo(SUMMARY.dcaReturn());
    assertThat(summary.dcaDifference()).isEqualTo(SUMMARY.dcaDifference());
    assertThat(summary.uninvestedCash()).isEqualTo(SUMMARY.uninvestedCash());
    assertThat(summary.dcaProfit()).isEqualTo(SUMMARY.dcaProfit());
    assertThat(summary.dcaFinalCapital()).isEqualTo(SUMMARY.dcaFinalCapital());
    assertThat(summary.dcaMaxDrawdown()).isEqualTo(SUMMARY.dcaMaxDrawdown());
    assertThat(summary.dcaTradeCount()).isEqualTo(SUMMARY.dcaTradeCount());
    assertThat(summary.dcaWinRate()).isEqualTo(SUMMARY.dcaWinRate());
    assertThat(summary.beatDcaShare()).isEqualTo(SUMMARY.beatDcaShare());
    assertThat(summary.returnHistogram()).isEqualTo(SUMMARY.returnHistogram());
  }

  @Test
  void rejects_empty_scenarios() {
    assertThatThrownBy(() -> StrategySimulationSummary.of(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
