package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.support.FixedRandom;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class OptionActivityTest {

  private static final long VOLUME = 1_000_000;
  private static final long SEED = 42;
  private static final double YEARS = 0.1;
  private static final LocalDate SESSION = LocalDate.of(2026, 3, 2);
  private static final LocalDate EXPIRY = LocalDate.of(2026, 3, 20);
  private static final double[] DISTANCES = {0, 0.5, 1, 2.5, -2.5, 10, 30};

  private static OptionActivity seeded() {
    return new OptionActivity(OptionActivityParameters.standard(), SeededRandomProvider::new);
  }

  private static OptionActivity fixed(double gaussian) {
    return new OptionActivity(
        OptionActivityParameters.standard(), seed -> new FixedRandom(gaussian));
  }

  private static ActivityLevels baseLevels(OptionActivity activity) {
    return activity.levels(SEED, SESSION, EXPIRY, OptionType.CALL, VOLUME, YEARS);
  }

  static Stream<Arguments> referenceLevels() {
    return Stream.of(
        Arguments.of(
            0.0,
            0,
            4412.484512922977,
            17649.93805169191,
            new long[] {4412, 2958, 1983, 597, 597, 1, 0},
            new long[] {17650, 11831, 7931, 2389, 2389, 6, 0}),
        Arguments.of(
            0.0,
            30,
            3176.1532322350245,
            17649.93805169191,
            new long[] {3176, 2129, 1427, 430, 430, 1, 0},
            new long[] {17650, 11831, 7931, 2389, 2389, 6, 0}),
        Arguments.of(
            0.0,
            365,
            80.81747294082938,
            17649.93805169191,
            new long[] {81, 54, 36, 11, 11, 0, 0},
            new long[] {17650, 11831, 7931, 2389, 2389, 6, 0}),
        Arguments.of(
            1.0,
            0,
            7274.957073091006,
            29099.828292364025,
            new long[] {7275, 4877, 3269, 985, 985, 2, 0},
            new long[] {29100, 19506, 13075, 3938, 3938, 10, 0}));
  }

  @ParameterizedTest
  @MethodSource("referenceLevels")
  void reference_levels_with_fixed_noise(
      double gaussian,
      int days,
      double atmVolume,
      double atmOpenInterest,
      long[] volumes,
      long[] openInterests) {
    ActivityLevels levels =
        fixed(gaussian).levels(SEED, SESSION, EXPIRY, OptionType.CALL, VOLUME, days / 365.0);

    assertThat(levels.atmVolume()).isCloseTo(atmVolume, within(atmVolume * 1e-9));
    assertThat(levels.atmOpenInterest()).isCloseTo(atmOpenInterest, within(atmOpenInterest * 1e-9));
    for (int i = 0; i < DISTANCES.length; i++) {
      assertThat(levels.volume(DISTANCES[i])).as("volume d=%s", DISTANCES[i]).isEqualTo(volumes[i]);
      assertThat(levels.openInterest(DISTANCES[i]))
          .as("openInterest d=%s", DISTANCES[i])
          .isEqualTo(openInterests[i]);
    }
  }

  @Test
  void never_increases_away_from_the_money() {
    OptionActivity activity = seeded();

    for (int key = 0; key < 50; key++) {
      ActivityLevels levels =
          activity.levels(SEED, SESSION.plusDays(key), EXPIRY, OptionType.PUT, VOLUME, YEARS);
      long previousVolume = Long.MAX_VALUE;
      long previousOpenInterest = Long.MAX_VALUE;
      for (int step = 0; step <= 1200; step++) {
        double distance = step * 0.01;
        long volume = levels.volume(distance);
        long openInterest = levels.openInterest(distance);
        assertThat(volume).isBetween(0L, previousVolume);
        assertThat(openInterest).isBetween(0L, previousOpenInterest);
        assertThat(levels.volume(-distance)).isEqualTo(volume);
        assertThat(levels.openInterest(-distance)).isEqualTo(openInterest);
        previousVolume = volume;
        previousOpenInterest = openInterest;
      }
    }
  }

  @Test
  void zero_underlying_volume_gives_zero_activity() {
    ActivityLevels levels = seeded().levels(SEED, SESSION, EXPIRY, OptionType.CALL, 0, YEARS);

    for (double distance : DISTANCES) {
      assertThat(levels.volume(distance)).isZero();
      assertThat(levels.openInterest(distance)).isZero();
    }
  }

  @Test
  void same_key_same_levels() {
    ActivityLevels first = baseLevels(seeded());
    ActivityLevels second = baseLevels(seeded());

    assertThat(Double.doubleToLongBits(first.atmVolume()))
        .isEqualTo(Double.doubleToLongBits(second.atmVolume()));
    assertThat(Double.doubleToLongBits(first.atmOpenInterest()))
        .isEqualTo(Double.doubleToLongBits(second.atmOpenInterest()));
    assertThat(first).isEqualTo(second);
  }

  @Test
  void each_key_component_changes_the_noise() {
    OptionActivity activity = seeded();
    double base = baseLevels(activity).atmVolume();

    double otherSeed =
        activity.levels(43, SESSION, EXPIRY, OptionType.CALL, VOLUME, YEARS).atmVolume();
    double otherSession =
        activity
            .levels(SEED, SESSION.plusDays(1), EXPIRY, OptionType.CALL, VOLUME, YEARS)
            .atmVolume();
    double otherExpiry =
        activity
            .levels(SEED, SESSION, LocalDate.of(2026, 4, 17), OptionType.CALL, VOLUME, YEARS)
            .atmVolume();
    double otherType =
        activity.levels(SEED, SESSION, EXPIRY, OptionType.PUT, VOLUME, YEARS).atmVolume();

    assertThat(otherSeed).isNotEqualTo(base);
    assertThat(otherSession).isNotEqualTo(base);
    assertThat(otherExpiry).isNotEqualTo(base);
    assertThat(otherType).isNotEqualTo(base);
  }

  @Test
  void contract_seed_is_a_pure_function() {
    assertThat(OptionActivity.contractSeed(SEED, SESSION, EXPIRY, OptionType.CALL))
        .isEqualTo(OptionActivity.contractSeed(SEED, SESSION, EXPIRY, OptionType.CALL));

    Set<Long> seeds = new HashSet<>();
    for (long seed = 0; seed < 5; seed++) {
      for (int session = 0; session < 10; session++) {
        for (int expiry = 0; expiry < 100; expiry++) {
          for (OptionType type : OptionType.values()) {
            seeds.add(
                OptionActivity.contractSeed(
                    seed, SESSION.plusDays(session), EXPIRY.plusDays(expiry), type));
          }
        }
      }
    }

    assertThat(seeds).hasSize(10_000);
  }

  @Test
  void seeds_are_pinned() {
    assertThat(OptionActivity.scenarioSeed(new UUID(7, 11), 1)).isEqualTo(-3426144518221450597L);
    assertThat(OptionActivity.contractSeed(SEED, SESSION, EXPIRY, OptionType.CALL))
        .isEqualTo(7448954529328467335L);
  }

  @Test
  void scenario_seed_is_a_pure_function_of_asset_and_path() {
    UUID asset = new UUID(7, 11);
    long base = OptionActivity.scenarioSeed(asset, 0);

    assertThat(OptionActivity.scenarioSeed(new UUID(7, 11), 0)).isEqualTo(base);
    assertThat(OptionActivity.scenarioSeed(asset, 1)).isNotEqualTo(base);
    assertThat(OptionActivity.scenarioSeed(new UUID(8, 11), 0)).isNotEqualTo(base);
    assertThat(OptionActivity.scenarioSeed(new UUID(7, 12), 0)).isNotEqualTo(base);
    assertThat(OptionActivity.scenarioSeed(new UUID(11, 7), 0)).isNotEqualTo(base);

    Set<Long> seeds = new HashSet<>();
    for (long high = 0; high < 10; high++) {
      for (long low = 0; low < 10; low++) {
        for (int path = 0; path < 10; path++) {
          seeds.add(OptionActivity.scenarioSeed(new UUID(high, low), path));
        }
      }
    }
    assertThat(seeds).hasSize(1000);
  }

  @Test
  void scenario_seed_rejects_a_null_asset() {
    assertThatThrownBy(() -> OptionActivity.scenarioSeed(null, 0))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void noise_has_unit_mean() {
    OptionActivity activity = seeded();
    LocalDate first = LocalDate.of(2026, 1, 2);
    double reference = VOLUME * OptionActivityParameters.standard().volumeRatio();
    int keys = 20_000;

    double sum = 0;
    for (int i = 0; i < keys; i++) {
      LocalDate session = first.plusDays(i);
      ActivityLevels levels =
          activity.levels(SEED, session, session.plusDays(30), OptionType.CALL, VOLUME, 0);
      sum += levels.atmVolume() / reference;
    }

    // Varianza del ruido e^(eta^2) - 1 = 0.284: error tipico 0.0038 con n = 20.000; 4 sigmas.
    assertThat(sum / keys).isCloseTo(1.0, within(0.015));
  }

  @Test
  void longer_tenor_trades_less() {
    OptionActivity activity = seeded();
    ActivityLevels spot = activity.levels(SEED, SESSION, EXPIRY, OptionType.CALL, VOLUME, 0);
    ActivityLevels year = activity.levels(SEED, SESSION, EXPIRY, OptionType.CALL, VOLUME, 1);

    assertThat(year.atmVolume() / spot.atmVolume())
        .isCloseTo(Math.exp(-4), within(Math.exp(-4) * 1e-12));
    assertThat(year.atmOpenInterest()).isEqualTo(spot.atmOpenInterest());
  }

  @Test
  void rejects_negative_underlying_volume() {
    OptionActivity activity = seeded();

    assertThatThrownBy(() -> activity.levels(SEED, SESSION, EXPIRY, OptionType.CALL, -1, YEARS))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN})
  void rejects_invalid_years(double years) {
    OptionActivity activity = seeded();

    assertThatThrownBy(() -> activity.levels(SEED, SESSION, EXPIRY, OptionType.CALL, VOLUME, years))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_nan_distance() {
    ActivityLevels levels = baseLevels(seeded());

    assertThatThrownBy(() -> levels.volume(Double.NaN))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> levels.openInterest(Double.NaN))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_key_components() {
    OptionActivity activity = seeded();

    assertThatThrownBy(() -> activity.levels(SEED, null, EXPIRY, OptionType.CALL, VOLUME, YEARS))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> activity.levels(SEED, SESSION, null, OptionType.CALL, VOLUME, YEARS))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> activity.levels(SEED, SESSION, EXPIRY, null, VOLUME, YEARS))
        .isInstanceOf(NullPointerException.class);
  }
}
