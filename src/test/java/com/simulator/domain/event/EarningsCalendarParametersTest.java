package com.simulator.domain.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.AssetProfiles;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EarningsCalendarParametersTest {

  private static final Set<String> INDEXES = Set.of("global-index", "sector-index");

  @Test
  void standard_values() {
    var standard = EarningsCalendarParameters.standard();

    assertThat(standard.intervalSessions()).isEqualTo(63);
    assertThat(standard.expectedMove()).isEqualTo(0.05);
    assertThat(standard.indexProfileIds())
        .containsExactlyInAnyOrder(
            AssetProfiles.GLOBAL_INDEX.id(), AssetProfiles.SECTOR_INDEX.id());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejects_interval_below_one(int interval) {
    assertThatThrownBy(() -> new EarningsCalendarParameters(interval, 0.05, INDEXES))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0, -0.01, 1.01, Double.NaN})
  void rejects_expected_move_outside_the_open_closed_unit_interval(double move) {
    assertThatThrownBy(() -> new EarningsCalendarParameters(63, move, INDEXES))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0001, 1.0})
  void accepts_the_bounds_of_the_expected_move(double move) {
    assertThat(new EarningsCalendarParameters(1, move, INDEXES).expectedMove()).isEqualTo(move);
  }

  @Test
  void copies_index_profiles_defensively() {
    var source = new HashSet<>(INDEXES);
    var parameters = new EarningsCalendarParameters(63, 0.05, source);

    source.add("other");

    assertThat(parameters.indexProfileIds()).containsExactlyInAnyOrderElementsOf(INDEXES);
    assertThatThrownBy(() -> parameters.indexProfileIds().add("other"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejects_null_index_profiles() {
    assertThatThrownBy(() -> new EarningsCalendarParameters(63, 0.05, null))
        .isInstanceOf(NullPointerException.class);
  }
}
