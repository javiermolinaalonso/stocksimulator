package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.EquitySurfaceProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CalibrationGridTest {

  private static final double DIVIDEND = 0.017;

  @Test
  void enumerates_in_a_fixed_order() {
    CalibrationGrid grid =
        new CalibrationGrid(
            List.of(0.02, 0.03), List.of(3.0, 5.0), List.of(0.0, 0.1), List.of(0.30, 0.45));
    List<EquitySurfaceProfile> expected = new ArrayList<>();
    for (double premium : List.of(0.02, 0.03)) {
      for (double speed : List.of(3.0, 5.0)) {
        for (double minSkew : List.of(0.0, 0.1)) {
          for (double maxSkew : List.of(0.30, 0.45)) {
            expected.add(new EquitySurfaceProfile(premium, speed, minSkew, maxSkew, DIVIDEND));
          }
        }
      }
    }

    List<EquitySurfaceProfile> profiles = grid.profiles(DIVIDEND);

    assertThat(profiles).hasSize(16).containsExactlyElementsOf(expected);
  }

  @Test
  void skips_min_skew_above_max_skew() {
    CalibrationGrid grid =
        new CalibrationGrid(List.of(0.02), List.of(3.0), List.of(0.1, 0.5), List.of(0.3));

    assertThat(grid.profiles(DIVIDEND))
        .containsExactly(new EquitySurfaceProfile(0.02, 3.0, 0.1, 0.3, DIVIDEND));
  }

  static Stream<Arguments> invalidGrids() {
    List<Double> one = List.of(0.1);
    return Stream.of(
        Arguments.of(List.of(), one, one, one),
        Arguments.of(one, List.of(), one, one),
        Arguments.of(one, one, List.of(), one),
        Arguments.of(one, one, one, List.of()),
        Arguments.of(one, List.of(0.0), one, one),
        Arguments.of(List.of(-0.01), one, one, one),
        Arguments.of(one, one, List.of(-0.1), one),
        Arguments.of(one, one, one, List.of(Double.NaN)),
        Arguments.of(List.of(Double.POSITIVE_INFINITY), one, one, one));
  }

  @ParameterizedTest
  @MethodSource("invalidGrids")
  void rejects_empty_lists_or_invalid_values(
      List<Double> premiums, List<Double> speeds, List<Double> minSkews, List<Double> maxSkews) {
    assertThatThrownBy(() -> new CalibrationGrid(premiums, speeds, minSkews, maxSkews))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
