package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.support.RecordingPriceModel;
import com.simulator.support.TestMarketRegimes;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class AssetProfilesTest {

  private static final AssetProfiles STANDARD = AssetProfiles.standard();
  private static final PriceModels MODELS = PriceModels.standard();

  private static AssetProfile profile(String id) {
    return new AssetProfile(
        id, "Name " + id, 0.08, 0.25, 0.05, 0.88, 0.06, 7, TestMarketRegimes.chain());
  }

  @Test
  void standard_lists_the_four_profiles_in_table_order() {
    assertThat(STANDARD.all())
        .extracting(AssetProfile::id)
        .containsExactly("global-index", "sector-index", "large-cap", "small-cap");
    assertThat(STANDARD.all())
        .extracting(AssetProfile::name)
        .containsExactly(
            "Índice global",
            "Índice sectorial",
            "Acción de gran capitalización",
            "Acción de pequeña capitalización");
  }

  @ParameterizedTest
  @CsvSource({
    "global-index, 0.07, 0.15, 0.03, 0.90, 0.10, 10",
    "sector-index, 0.08, 0.20, 0.04, 0.89, 0.08, 8",
    "large-cap, 0.08, 0.25, 0.05, 0.88, 0.06, 7",
    "small-cap, 0.10, 0.40, 0.08, 0.85, 0.04, 6"
  })
  void standard_profiles_hold_the_table_values(
      String id,
      double drift,
      double volatility,
      double alpha,
      double beta,
      double gamma,
      double degreesOfFreedom) {
    AssetProfile profile =
        STANDARD.all().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();

    assertThat(profile.annualDrift()).isEqualTo(drift);
    assertThat(profile.annualVolatility()).isEqualTo(volatility);
    assertThat(profile.alpha()).isEqualTo(alpha);
    assertThat(profile.beta()).isEqualTo(beta);
    assertThat(profile.gamma()).isEqualTo(gamma);
    assertThat(profile.degreesOfFreedom()).isEqualTo(degreesOfFreedom);
  }

  @Test
  void the_default_profile_is_the_large_cap() {
    assertThat(STANDARD.defaultProfile().id()).isEqualTo("large-cap");
    assertThat(STANDARD.defaultProfile()).isSameAs(AssetProfiles.LARGE_CAP);
  }

  @Test
  void rejects_an_empty_list() {
    assertThatThrownBy(() -> new AssetProfiles(List.of(), profile("a")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_duplicated_ids() {
    assertThatThrownBy(() -> new AssetProfiles(List.of(profile("a"), profile("a")), profile("a")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_a_default_profile_that_is_not_in_the_list() {
    assertThatThrownBy(() -> new AssetProfiles(List.of(profile("a")), profile("b")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void all_is_immutable() {
    List<AssetProfile> all = STANDARD.all();

    assertThatThrownBy(() -> all.add(profile("x")))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  private static final MarketRegime BULL = MarketRegime.CALM_BULL;
  private static final MarketRegime SIDEWAYS = MarketRegime.SIDEWAYS;
  private static final MarketRegime BEAR = MarketRegime.VOLATILE_BEAR;

  private static AssetProfile standardProfile(String id) {
    return STANDARD.all().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
  }

  private static double drift(AssetProfile profile, MarketRegime regime) {
    return profile.regimes().regimeDrift(regime, profile.annualDrift(), profile.annualVolatility());
  }

  private static double volatility(AssetProfile profile, MarketRegime regime) {
    return profile.regimes().regimeVolatility(regime, profile.annualVolatility());
  }

  @ParameterizedTest
  @CsvSource({
    "global-index, 252, 105, 42",
    "sector-index, 210, 105, 63",
    "large-cap, 189, 105, 63",
    "small-cap, 147, 84, 84"
  })
  void standard_profiles_hold_the_regime_durations(
      String id, int calmBull, int sideways, int volatileBear) {
    MarketRegimeChain regimes = standardProfile(id).regimes();

    assertThat(regimes.meanDuration(BULL)).isEqualTo(calmBull);
    assertThat(regimes.meanDuration(SIDEWAYS)).isEqualTo(sideways);
    assertThat(regimes.meanDuration(BEAR)).isEqualTo(volatileBear);
  }

  @ParameterizedTest
  @CsvSource({
    "global-index, 18144, 9555, 2436, 30135",
    "sector-index, 15120, 9555, 3654, 28329",
    "large-cap, 13608, 9555, 3654, 26817",
    "small-cap, 10584, 7644, 4872, 23100"
  })
  void stationary_distribution_of_each_profile(
      String id, double calmBull, double sideways, double volatileBear, double total) {
    MarketRegimeChain regimes = standardProfile(id).regimes();

    assertThat(regimes.stationaryProbability(BULL)).isCloseTo(calmBull / total, within(1e-12));
    assertThat(regimes.stationaryProbability(SIDEWAYS)).isCloseTo(sideways / total, within(1e-12));
    assertThat(regimes.stationaryProbability(BEAR)).isCloseTo(volatileBear / total, within(1e-12));
  }

  static Stream<Arguments> profilePairs() {
    List<AssetProfile> all = AssetProfiles.standard().all();
    return IntStream.range(0, all.size())
        .boxed()
        .flatMap(i ->
            IntStream.range(i + 1, all.size()).mapToObj(j -> Arguments.of(all.get(i), all.get(j))));
  }

  @ParameterizedTest
  @MethodSource("profilePairs")
  void every_profile_has_its_own_transition_matrix(AssetProfile first, AssetProfile second) {
    boolean differs =
        Stream.of(MarketRegime.values())
            .anyMatch(from ->
                Stream.of(MarketRegime.values())
                    .anyMatch(to ->
                        first.regimes().transitionProbability(from, to)
                            != second.regimes().transitionProbability(from, to)));

    assertThat(differs).as("%s and %s share a matrix", first.id(), second.id()).isTrue();
  }

  @Test
  void small_cap_bears_last_longer_and_are_more_volatile_than_global_index_bears() {
    AssetProfile small = AssetProfiles.SMALL_CAP;
    AssetProfile global = AssetProfiles.GLOBAL_INDEX;

    assertThat(small.regimes().meanDuration(BEAR))
        .isGreaterThan(global.regimes().meanDuration(BEAR));
    assertThat(volatility(small, BEAR)).isCloseTo(0.6297, within(5e-4));
    assertThat(volatility(global, BEAR)).isCloseTo(0.2750, within(5e-4));
    assertThat(volatility(small, BEAR)).isGreaterThan(volatility(global, BEAR));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void bears_are_shorter_than_bulls_but_more_volatile(AssetProfile profile) {
    assertThat(profile.regimes().meanDuration(BEAR))
        .isLessThan(profile.regimes().meanDuration(BULL));
    assertThat(volatility(profile, BEAR))
        .isGreaterThan(volatility(profile, SIDEWAYS))
        .isGreaterThan(volatility(profile, BULL));
    assertThat(volatility(profile, SIDEWAYS)).isGreaterThan(volatility(profile, BULL));
    assertThat(drift(profile, BULL)).isGreaterThan(drift(profile, SIDEWAYS)).isGreaterThan(0);
    assertThat(drift(profile, SIDEWAYS)).isGreaterThan(drift(profile, BEAR));
    assertThat(drift(profile, BEAR)).isNegative();
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void durations_are_months_not_days(AssetProfile profile) {
    for (MarketRegime regime : MarketRegime.values()) {
      assertThat(profile.regimes().meanDuration(regime)).isBetween(21, 252);
    }
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void regimes_keep_the_drift_and_volatility_of_each_profile(AssetProfile profile) {
    double meanDrift = 0;
    double meanVariance = 0;
    for (MarketRegime regime : MarketRegime.values()) {
      double weight = profile.regimes().stationaryProbability(regime);
      meanDrift += weight * drift(profile, regime);
      meanVariance += weight * volatility(profile, regime) * volatility(profile, regime);
    }

    assertThat(meanDrift).isCloseTo(profile.annualDrift(), within(1e-12));
    assertThat(meanVariance)
        .isCloseTo(profile.annualVolatility() * profile.annualVolatility(), within(1e-12));
  }

  @Test
  void large_cap_regime_values() {
    AssetProfile largeCap = AssetProfiles.LARGE_CAP;

    assertThat(drift(largeCap, BULL)).isCloseTo(0.1701, within(5e-4));
    assertThat(drift(largeCap, SIDEWAYS)).isCloseTo(0.0701, within(5e-4));
    assertThat(drift(largeCap, BEAR)).isCloseTo(-0.2299, within(5e-4));
    assertThat(volatility(largeCap, BULL)).isCloseTo(0.1888, within(5e-4));
    assertThat(volatility(largeCap, SIDEWAYS)).isCloseTo(0.2360, within(5e-4));
    assertThat(volatility(largeCap, BEAR)).isCloseTo(0.4247, within(5e-4));
  }

  static Stream<Arguments> everyProfileWithEveryModel() {
    return AssetProfiles.standard().all().stream()
        .flatMap(profile ->
            MODELS.descriptors().stream()
                .map(descriptor -> Arguments.of(profile, descriptor.id())));
  }

  @ParameterizedTest
  @MethodSource("everyProfileWithEveryModel")
  void every_profile_is_valid_for_every_model(AssetProfile profile, String modelId) {
    PriceModel model = MODELS.find(modelId);

    assertThat(model.settings(profile).modelId()).isEqualTo(modelId);
  }

  static Stream<AssetProfile> profiles() {
    return AssetProfiles.standard().all().stream();
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void every_gjr_garch_profile_has_finite_theoretical_kurtosis(AssetProfile profile) {
    Map<String, String> p = MODELS.find("gjr-garch-t").settings(profile).parameters();
    double alpha = Double.parseDouble(p.get("alpha"));
    double beta = Double.parseDouble(p.get("beta"));
    double gamma = Double.parseDouble(p.get("gamma"));
    double nu = Double.parseDouble(p.get("degreesOfFreedom"));
    GjrGarchParameters parameters =
        new GjrGarchParameters(
            Double.parseDouble(p.get("annualDrift")),
            Double.parseDouble(p.get("longRunVolatility")),
            alpha,
            beta,
            gamma,
            nu);

    assertThat(parameters.persistence())
        .as("persistence of %s (expected 0.98, 0.97, 0.96, 0.95)", profile.id())
        .isLessThan(1.0);
    assertThat(nu).as("degrees of freedom of %s", profile.id()).isGreaterThan(4.0);
    assertThat(kurtosisCondition(alpha, beta, gamma, nu))
        .as(
            "kurtosis condition of %s (expected 0.9896, 0.9705, 0.9517, 0.9549 in table order)",
            profile.id())
        .isLessThan(1.0);
  }

  @Test
  void the_kurtosis_check_rejects_a_stationary_profile_with_infinite_kurtosis() {
    assertThat(new GjrGarchParameters(0.08, 0.25, 0.10, 0.80, 0.10, 5).persistence())
        .isLessThan(1.0);
    // kappa = 9: 0.64 + 0.24 + 9 * 0.025 = 1.105
    assertThat(kurtosisCondition(0.10, 0.80, 0.10, 5)).isGreaterThanOrEqualTo(1.0);
    assertThat(kurtosisCondition(0.10, 0.80, 0.10, 4)).isGreaterThanOrEqualTo(1.0);
  }

  // Existe solo aquí: ninguna rama de producción usa la curtosis teórica.
  private static double kurtosisCondition(double alpha, double beta, double gamma, double nu) {
    if (nu <= 4) {
      return Double.POSITIVE_INFINITY;
    }
    double kappa = 3 * (nu - 2) / (nu - 4);
    double shock = alpha + gamma / 2;
    return beta * beta
        + 2 * beta * shock
        + kappa * (alpha * alpha + alpha * gamma + gamma * gamma / 2);
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void brownian_and_gjr_garch_share_drift_and_volatility_for_every_profile(AssetProfile profile) {
    PriceModelSettings gbm = MODELS.find("gbm").settings(profile);
    PriceModelSettings gjr = MODELS.find("gjr-garch-t").settings(profile);

    assertThat(gbm.parameters().get("annualDrift")).isEqualTo(gjr.parameters().get("annualDrift"));
    assertThat(MODELS.referenceAnnualVolatility(gbm))
        .isEqualTo(MODELS.referenceAnnualVolatility(gjr))
        .isEqualTo(profile.annualVolatility());
  }

  static Stream<String> modelIds() {
    return MODELS.descriptors().stream().map(descriptor -> descriptor.id());
  }

  @ParameterizedTest
  @MethodSource("modelIds")
  void default_profile_settings_equal_the_default_settings_of_every_model(String modelId) {
    PriceModel model = MODELS.find(modelId);

    assertThat(model.settings(STANDARD.defaultProfile())).isEqualTo(model.settings(Map.of()));
  }

  @Test
  void a_model_without_profile_translation_uses_its_default_settings() {
    RecordingPriceModel model = new RecordingPriceModel();

    assertThat(model.profileValues(STANDARD.defaultProfile())).isEmpty();
    assertThat(model.settings(STANDARD.defaultProfile())).isEqualTo(model.settings(Map.of()));
  }

  @ParameterizedTest
  @MethodSource("modelIds")
  void every_model_gives_distinct_settings_for_each_profile(String modelId) {
    PriceModel model = MODELS.find(modelId);

    assertThat(STANDARD.all().stream().map(model::settings).distinct())
        .hasSize(STANDARD.all().size());
  }
}
