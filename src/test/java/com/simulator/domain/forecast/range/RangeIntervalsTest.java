package com.simulator.domain.forecast.range;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RangeIntervalsTest {

  // Solo absorbe el redondeo de pasar porcentajes enteros a fracciones.
  private static final double ROUNDING = 1e-12;

  @ParameterizedTest
  @CsvSource({"0, 90", "50, 100", "90, 90", "90, 50"})
  void rejects_invalid_intervals(int inner, int outer) {
    assertThatIllegalArgumentException().isThrownBy(() -> new RangeIntervals(inner, outer));
  }

  @ParameterizedTest
  @CsvSource({"1, 99", "50, 90"})
  void accepts_whole_percents_from_1_to_99_with_inner_below_outer(int inner, int outer) {
    RangeIntervals intervals = new RangeIntervals(inner, outer);

    assertThat(intervals.inner()).isEqualTo(inner);
    assertThat(intervals.outer()).isEqualTo(outer);
  }

  @ParameterizedTest
  @CsvSource({
    "50, 90, 0.50, 0.40, 0.05, 0.05",
    "30, 80, 0.30, 0.50, 0.10, 0.10",
    "1, 99, 0.01, 0.98, 0.005, 0.005"
  })
  void expected_shares(
      int inner, int outer, double insideInner, double outerOnly, double below, double above) {
    RangeIntervals intervals = new RangeIntervals(inner, outer);

    assertThat(intervals.expectedShare(RangePosition.INSIDE_INNER))
        .isCloseTo(insideInner, within(ROUNDING));
    assertThat(intervals.expectedShare(RangePosition.OUTER_ONLY))
        .isCloseTo(outerOnly, within(ROUNDING));
    assertThat(intervals.expectedShare(RangePosition.BELOW)).isCloseTo(below, within(ROUNDING));
    assertThat(intervals.expectedShare(RangePosition.ABOVE)).isCloseTo(above, within(ROUNDING));
    assertThat(Arrays.stream(RangePosition.values()).mapToDouble(intervals::expectedShare).sum())
        .isCloseTo(1.0, within(ROUNDING));
  }
}
