package com.simulator.domain.statistics.facts;

import static com.simulator.domain.statistics.facts.StylizedFactsTest.section;
import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.AssetProfile;
import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.engine.GeometricBrownianMotionModel;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.support.TestCandles;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

// Semilla 42, 100 caminos × 2520 sesiones por perfil, simulado una sola vez. Las métricas diarias
// (volatilidad, deriva, curtosis, memoria) se conservan; la dispersión de los rendimientos anuales
// crece un 6–10 % por la persistencia de la deriva de cada régimen y por eso no se mide aquí.
class MarketRegimeStylizedFactsTest {

  private static final int PATHS = 100;
  private static final int CANDLES = 2520;
  private static final PriceModels MODELS = PriceModels.standard();
  private static final Map<String, Run> RUNS = runs();

  private record Run(
      PriceModelSettings settings, List<List<Candle>> candles, StylizedFacts facts) {}

  private static Map<String, Run> runs() {
    Map<String, Run> runs = new LinkedHashMap<>();
    for (AssetProfile profile : AssetProfiles.standard().all()) {
      PriceModelSettings settings =
          MODELS.settings("gbm", new GeometricBrownianMotionModel().settings(profile).parameters());
      List<List<Candle>> candles = TestCandles.simulated(PATHS, CANDLES, settings);
      runs.put(profile.id(), new Run(settings, candles, StylizedFacts.of(candles)));
    }
    return runs;
  }

  static Stream<Arguments> profiles() {
    return AssetProfiles.standard().all().stream()
        .map(p -> Arguments.of(p.id(), p.annualDrift(), p.annualVolatility()));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void settings_carry_the_profile(String id, double drift, double volatility) {
    assertThat(RUNS.get(id).settings().assetProfile()).contains(id);
  }

  // Error típico ≈ 0,8–0,9 % (la cuota de tiempo bajista por camino oscila) más sesgo de Jensen de
  // −0,3/−0,4 %: 0,05 son unos 5 errores típicos.
  @ParameterizedTest
  @MethodSource("profiles")
  void realized_volatility_matches_the_profile(String id, double drift, double volatility) {
    double ratio = distribution(id).annualizedVolatility() / volatility;

    assertThat(Math.abs(ratio - 1)).isLessThanOrEqualTo(0.05);
  }

  // 1000 años-camino: error típico σ/√1000, inflado ≈ 10 % por la cuota de regímenes; 4,5 veces.
  @ParameterizedTest
  @MethodSource("profiles")
  void realized_drift_matches_the_profile(String id, double drift, double volatility) {
    ReturnDistribution distribution = distribution(id);
    double realized =
        distribution.annualizedMean()
            + distribution.annualizedVolatility() * distribution.annualizedVolatility() / 2;

    assertThat(Math.abs(realized - drift)).isLessThanOrEqualTo(4.5 * volatility / Math.sqrt(1000));
  }

  // Teórica de la mezcla: 3·Σπs⁴ ≈ 4,6–4,8; el browniano puro da 3.
  @ParameterizedTest
  @MethodSource("profiles")
  void returns_have_heavy_tails(String id, double drift, double volatility) {
    assertThat(distribution(id).kurtosis()).isGreaterThan(3.5);
  }

  // Teórica ≈ 0,12–0,14 frente a una banda de 0,039.
  @ParameterizedTest
  @MethodSource("profiles")
  void absolute_returns_cluster_up_to_lag_10(String id, double drift, double volatility) {
    ReturnMemory memory = memory(id);

    assertThat(memory.absoluteAutocorrelations().subList(0, 10))
        .allSatisfy(rho -> assertThat(rho).isGreaterThan(memory.band()));
  }

  // Teórica < 0,003: los regímenes no regalan autocorrelación diaria explotable.
  @ParameterizedTest
  @MethodSource("profiles")
  void returns_themselves_have_no_memory_up_to_lag_20(String id, double drift, double volatility) {
    assertThat(memory(id).returnAutocorrelations())
        .hasSize(20)
        .allSatisfy(rho -> assertThat(Math.abs(rho)).isLessThan(0.02));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void candles_keep_their_invariants(String id, double drift, double volatility) {
    assertThat(RUNS.get(id).candles())
        .flatExtracting(path -> path)
        .allSatisfy(candle -> {
          assertThat(candle.low()).isLessThanOrEqualTo(Math.min(candle.open(), candle.close()));
          assertThat(Math.max(candle.open(), candle.close())).isLessThanOrEqualTo(candle.high());
          assertThat(candle.volume()).isGreaterThanOrEqualTo(0);
          assertThat(List.of(candle.open(), candle.high(), candle.low(), candle.close()))
              .allSatisfy(price -> assertThat(price).isFinite().isPositive());
        });
  }

  private static ReturnDistribution distribution(String id) {
    return section(RUNS.get(id).facts(), ReturnDistribution.class);
  }

  private static ReturnMemory memory(String id) {
    return section(RUNS.get(id).facts(), ReturnMemory.class);
  }
}
