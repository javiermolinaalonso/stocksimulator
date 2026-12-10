package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.support.RecordingPriceModel;
import java.util.List;
import java.util.Map;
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
    return new AssetProfile(id, "Name " + id, 0.08, 0.25, 0.05, 0.88, 0.06, 7);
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
