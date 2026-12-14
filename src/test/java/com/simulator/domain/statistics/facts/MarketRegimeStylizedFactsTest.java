package com.simulator.domain.statistics.facts;

import static com.simulator.domain.statistics.facts.StylizedFactsTest.section;
import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.AssetProfile;
import com.simulator.domain.engine.AssetProfiles;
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

// Semilla 42, 100 caminos × 2520 sesiones por (modelo, perfil), simulado una sola vez. Las métricas
// diarias (volatilidad, deriva, curtosis, memoria) se conservan; la dispersión de los rendimientos
// anuales crece un 6–10 % por la persistencia de la deriva de cada régimen y por eso no se mide
// aquí. Para GARCH hay además una ejecución base por perfil sin regímenes: 12 ejecuciones.
class MarketRegimeStylizedFactsTest {

  private static final int PATHS = 100;
  private static final int CANDLES = 2520;
  private static final String GBM = "gbm";
  private static final String GARCH = "gjr-garch-t";
  private static final PriceModels MODELS = PriceModels.standard();
  private static final Map<String, Run> RUNS = runs();
  private static final Map<String, Run> BASE_RUNS = baseRuns();

  private record Run(
      PriceModelSettings settings, List<List<Candle>> candles, StylizedFacts facts) {}

  private static Run run(PriceModelSettings settings) {
    List<List<Candle>> candles = TestCandles.simulated(PATHS, CANDLES, settings);
    return new Run(settings, candles, StylizedFacts.of(candles));
  }

  private static String key(String modelId, String profileId) {
    return modelId + "/" + profileId;
  }

  private static Map<String, Run> runs() {
    Map<String, Run> runs = new LinkedHashMap<>();
    for (String modelId : List.of(GBM, GARCH)) {
      for (AssetProfile profile : AssetProfiles.standard().all()) {
        Map<String, String> parameters = MODELS.find(modelId).settings(profile).parameters();
        runs.put(key(modelId, profile.id()), run(MODELS.settings(modelId, parameters)));
      }
    }
    return runs;
  }

  private static Map<String, Run> baseRuns() {
    Map<String, Run> runs = new LinkedHashMap<>();
    for (AssetProfile profile : AssetProfiles.standard().all()) {
      runs.put(profile.id(), run(MODELS.find(GARCH).settings(profile)));
    }
    return runs;
  }

  static Stream<Arguments> profiles() {
    return Stream.of(GBM, GARCH)
        .flatMap(modelId ->
            AssetProfiles.standard().all().stream()
                .map(p -> Arguments.of(modelId, p.id(), p.annualDrift(), p.annualVolatility())));
  }

  static Stream<Arguments> garchProfiles() {
    return AssetProfiles.standard().all().stream().map(p -> Arguments.of(p.id()));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void settings_carry_the_profile(String modelId, String id, double drift, double volatility) {
    assertThat(RUNS.get(key(modelId, id)).settings().assetProfile()).contains(id);
  }

  // GBM: error típico ≈ 0,8–0,9 % (la cuota de tiempo bajista por camino oscila) más sesgo de
  // Jensen de −0,3/−0,4 %: 0,05 son unos 5 errores típicos. GARCH: el peor caso es el índice
  // global (p = 0,98), con sesgo de Jensen ≈ −1,2 % y error típico ≈ 1,5 % entre caminos; 0,075 ≈
  // |sesgo| + 4 errores típicos, aún más estricto que el 10 % de GjrGarchStylizedFactsTest.
  @ParameterizedTest
  @MethodSource("profiles")
  void realized_volatility_matches_the_profile(
      String modelId, String id, double drift, double volatility) {
    double ratio = distribution(modelId, id).annualizedVolatility() / volatility;

    assertThat(Math.abs(ratio - 1)).isLessThanOrEqualTo(GBM.equals(modelId) ? 0.05 : 0.075);
  }

  // 1000 años-camino: error típico σ/√1000, inflado ≈ 10 % por la cuota de regímenes; 4,5 veces.
  // En GARCH la media del log-rendimiento se conserva exactamente (plan de #209).
  @ParameterizedTest
  @MethodSource("profiles")
  void realized_drift_matches_the_profile(
      String modelId, String id, double drift, double volatility) {
    ReturnDistribution distribution = distribution(modelId, id);
    double realized =
        distribution.annualizedMean()
            + distribution.annualizedVolatility() * distribution.annualizedVolatility() / 2;

    assertThat(Math.abs(realized - drift)).isLessThanOrEqualTo(4.5 * volatility / Math.sqrt(1000));
  }

  // GBM: teórica de la mezcla 3·Σπs⁴ ≈ 4,6–4,8. GARCH: teórica ≈ 8–12; la muestral por camino
  // sale menor, pero queda por encima de 3,5.
  @ParameterizedTest
  @MethodSource("profiles")
  void returns_have_heavy_tails(String modelId, String id, double drift, double volatility) {
    assertThat(distribution(modelId, id).kurtosis()).isGreaterThan(3.5);
  }

  // GBM: teórica ≈ 0,12–0,14 frente a una banda de 0,039.
  @ParameterizedTest
  @MethodSource("profiles")
  void absolute_returns_cluster_up_to_lag_10(
      String modelId, String id, double drift, double volatility) {
    ReturnMemory memory = memory(modelId, id);

    assertThat(memory.absoluteAutocorrelations().subList(0, 10))
        .allSatisfy(rho -> assertThat(rho).isGreaterThan(memory.band()));
  }

  // Teórica < 0,003: los regímenes no regalan autocorrelación diaria explotable.
  @ParameterizedTest
  @MethodSource("profiles")
  void returns_themselves_have_no_memory_up_to_lag_20(
      String modelId, String id, double drift, double volatility) {
    assertThat(memory(modelId, id).returnAutocorrelations())
        .hasSize(20)
        .allSatisfy(rho -> assertThat(Math.abs(rho)).isLessThan(0.02));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void candles_keep_their_invariants(String modelId, String id, double drift, double volatility) {
    assertThat(RUNS.get(key(modelId, id)).candles())
        .flatExtracting(path -> path)
        .allSatisfy(candle -> {
          assertThat(candle.low()).isLessThanOrEqualTo(Math.min(candle.open(), candle.close()));
          assertThat(Math.max(candle.open(), candle.close())).isLessThanOrEqualTo(candle.high());
          assertThat(candle.volume()).isGreaterThanOrEqualTo(0);
          assertThat(List.of(candle.open(), candle.high(), candle.low(), candle.close()))
              .allSatisfy(price -> assertThat(price).isFinite().isPositive());
        });
  }

  @ParameterizedTest
  @MethodSource("garchProfiles")
  void base_runs_carry_no_profile(String id) {
    assertThat(BASE_RUNS.get(id).settings().assetProfile()).isEmpty();
  }

  // Estimación del plan: ≈ 1,2 (índice global) a 1,9 (gran y pequeña capitalización), con error
  // típico del cociente ≈ 5 %. «No se duplica» = cociente < 2,0.
  @ParameterizedTest
  @MethodSource("garchProfiles")
  void gjr_garch_volatility_persistence_does_not_double(String id) {
    double withRegimes = persistence(memory(GARCH, id));
    double base = persistence(section(BASE_RUNS.get(id).facts(), ReturnMemory.class));

    assertThat(withRegimes / base).isLessThan(2.0);
  }

  private static double persistence(ReturnMemory memory) {
    return memory.absoluteAutocorrelations().subList(0, 20).stream()
        .mapToDouble(Double::doubleValue)
        .average()
        .orElseThrow();
  }

  private static ReturnDistribution distribution(String modelId, String id) {
    return section(RUNS.get(key(modelId, id)).facts(), ReturnDistribution.class);
  }

  private static ReturnMemory memory(String modelId, String id) {
    return section(RUNS.get(key(modelId, id)).facts(), ReturnMemory.class);
  }
}
