package com.simulator.domain.forecast.range;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class MissSizesTest {

  // Solo absorbe el redondeo de la interpolación de percentiles.
  private static final double ROUNDING = 1e-12;

  @Test
  void describes_the_sizes() {
    MissSizes sizes = MissSizes.of(new double[] {0.04, 0.005, 0.06, 0.02});

    assertThat(sizes.count()).isEqualTo(4);
    assertThat(sizes.median()).isCloseTo(0.03, within(ROUNDING));
    assertThat(sizes.p90()).isCloseTo(0.054, within(ROUNDING));
    assertThat(sizes.max()).isEqualTo(0.06);
    assertThat(sizes.over1()).isEqualTo(3);
    assertThat(sizes.over3()).isEqualTo(2);
    assertThat(sizes.over5()).isEqualTo(1);
  }

  @Test
  void a_size_equal_to_the_threshold_does_not_exceed_it() {
    MissSizes sizes = MissSizes.of(new double[] {0.01, 0.03, 0.05});

    assertThat(sizes.over1()).isEqualTo(2);
    assertThat(sizes.over3()).isEqualTo(1);
    assertThat(sizes.over5()).isZero();
  }

  @Test
  void without_misses_the_sizes_are_not_a_number() {
    MissSizes sizes = MissSizes.of(new double[0]);

    assertThat(sizes.count()).isZero();
    assertThat(sizes.median()).isNaN();
    assertThat(sizes.p90()).isNaN();
    assertThat(sizes.max()).isNaN();
    assertThat(sizes.over1()).isZero();
    assertThat(sizes.over3()).isZero();
    assertThat(sizes.over5()).isZero();
  }
}
