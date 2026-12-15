package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.AssetProfile;
import com.simulator.domain.engine.AssetProfiles;
import com.simulator.support.TestSimulations;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class VolatilitySurfaceProfilesTest {

  private static final VolatilitySurfaceProfiles PROFILES = VolatilitySurfaceProfiles.standard();

  static Stream<Arguments> documentedTable() {
    return Stream.of(
        Arguments.of(AssetProfiles.GLOBAL_INDEX, new VolatilitySurfaceParameters(0.03, 0.30, 4.0)),
        Arguments.of(AssetProfiles.SECTOR_INDEX, new VolatilitySurfaceParameters(0.025, 0.25, 4.0)),
        Arguments.of(AssetProfiles.LARGE_CAP, new VolatilitySurfaceParameters(0.02, 0.15, 5.0)),
        Arguments.of(AssetProfiles.SMALL_CAP, new VolatilitySurfaceParameters(0.02, 0.10, 6.0)));
  }

  @ParameterizedTest
  @MethodSource("documentedTable")
  void standard_matches_the_documented_table(
      AssetProfile profile, VolatilitySurfaceParameters expected) {
    var settings = TestSimulations.gbm(0.08, 0.30).withAssetProfile(profile.id());

    assertThat(PROFILES.parametersFor(settings)).isEqualTo(expected);
  }

  @Test
  void standard_covers_every_asset_profile() {
    for (AssetProfile profile : AssetProfiles.standard().all()) {
      var settings = TestSimulations.gbm(0.08, 0.30).withAssetProfile(profile.id());

      assertThat(PROFILES.parametersFor(settings)).isNotNull();
    }
  }

  @Test
  void settings_without_profile_use_the_defaults() {
    var largeCap =
        PROFILES.parametersFor(
            TestSimulations.gbm(0.08, 0.30).withAssetProfile(AssetProfiles.LARGE_CAP.id()));

    assertThat(PROFILES.parametersFor(TestSimulations.gbm(0.08, 0.30))).isEqualTo(largeCap);
  }

  @Test
  void rejects_an_unknown_profile() {
    var settings = TestSimulations.gbm(0.08, 0.30).withAssetProfile("unknown");

    assertThatThrownBy(() -> PROFILES.parametersFor(settings))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_constructor_arguments() {
    var parameters = new VolatilitySurfaceParameters(0.02, 0.15, 5.0);

    assertThatThrownBy(() -> new VolatilitySurfaceProfiles(null, parameters))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new VolatilitySurfaceProfiles(Map.of(), null))
        .isInstanceOf(NullPointerException.class);
  }
}
