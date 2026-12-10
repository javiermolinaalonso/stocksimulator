package com.simulator.domain.statistics.facts;

import static com.simulator.domain.statistics.facts.StylizedFactsTest.section;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

// Semilla 42 (la de TestSimulations), 100 caminos × 2520 sesiones. Las tolerancias son las de #121
// y no se relajan sin decisión humana. Cada configuración se simula una sola vez.
class GjrGarchStylizedFactsTest {

  private static final int PATHS = 100;
  private static final int CANDLES = 2520;
  private static final int ROBUST_PATHS = 10;

  private static final List<List<Candle>> DEFAULT_CANDLES = simulate(Map.of());
  private static final StylizedFacts DEFAULT = StylizedFacts.of(DEFAULT_CANDLES);

  private static List<List<Candle>> simulate(Map<String, String> overrides) {
    return simulate(PATHS, overrides);
  }

  private static List<List<Candle>> simulate(int paths, Map<String, String> overrides) {
    return TestCandles.simulated(paths, CANDLES, TestSimulations.gjr(overrides));
  }

  private static double kurtosis(String degreesOfFreedom) {
    return section(
            StylizedFacts.of(simulate(Map.of("degreesOfFreedom", degreesOfFreedom))),
            ReturnDistribution.class)
        .kurtosis();
  }

  private static double lagOneLeverage(StylizedFacts facts) {
    return section(facts, LeverageEffect.class).correlations().get(0);
  }

  private static void assertValidCandles(List<List<Candle>> paths) {
    assertThat(paths)
        .flatExtracting(path -> path)
        .allSatisfy(candle -> {
          double bodyLow = Math.min(candle.open(), candle.close());
          double bodyHigh = Math.max(candle.open(), candle.close());
          assertThat(candle.low()).isLessThanOrEqualTo(bodyLow);
          assertThat(bodyHigh).isLessThanOrEqualTo(candle.high());
          assertThat(candle.volume()).isGreaterThanOrEqualTo(0);
          assertThat(List.of(candle.open(), candle.high(), candle.low(), candle.close()))
              .allSatisfy(price -> assertThat(price).isFinite().isPositive());
        });
  }

  @Test
  void absolute_returns_have_volatility_clustering_up_to_lag_10() {
    ReturnMemory memory = section(DEFAULT, ReturnMemory.class);

    assertThat(memory.band()).isCloseTo(1.96 / Math.sqrt(2519), within(1e-12));
    assertThat(memory.absoluteAutocorrelations().subList(0, 10))
        .allSatisfy(rho -> assertThat(rho).isGreaterThan(memory.band()));
  }

  @Test
  void returns_themselves_have_no_memory_up_to_lag_20() {
    assertThat(section(DEFAULT, ReturnMemory.class).returnAutocorrelations())
        .hasSize(20)
        .allSatisfy(rho -> assertThat(Math.abs(rho)).isLessThan(0.02));
  }

  @Test
  void kurtosis_is_heavy_tailed_and_grows_as_degrees_of_freedom_fall() {
    double k30 = kurtosis("30");
    double k10 = kurtosis("10");
    double k6 = kurtosis("6");

    assertThat(k30).isGreaterThan(3);
    assertThat(k30).isLessThan(k10);
    assertThat(k10).isLessThan(k6);
  }

  @Test
  void leverage_is_negative_and_vanishes_without_asymmetry() {
    double withAsymmetry = lagOneLeverage(DEFAULT);
    // α = 0,05 + 0,06/2: misma reacción media de la varianza, pero simétrica.
    double symmetric =
        lagOneLeverage(StylizedFacts.of(simulate(Map.of("alpha", "0.08", "gamma", "0"))));

    assertThat(withAsymmetry).isNegative();
    assertThat(Math.abs(symmetric)).isLessThan(Math.abs(withAsymmetry));
  }

  @Test
  void realized_volatility_is_close_to_the_long_run_volatility() {
    double ratio = section(DEFAULT, ReturnDistribution.class).annualizedVolatility() / 0.25;

    assertThat(Math.abs(ratio - 1)).isLessThan(0.10);
  }

  @Test
  void candles_keep_their_invariants() {
    assertValidCandles(DEFAULT_CANDLES);
  }

  @Test
  void extreme_tails_keep_prices_finite_and_candles_valid() {
    assertValidCandles(simulate(ROBUST_PATHS, Map.of("degreesOfFreedom", "2.05")));
  }
}
