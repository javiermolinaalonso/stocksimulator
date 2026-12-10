package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PathAveragesTest {

  @Test
  void mean_of_a_metric_across_paths() {
    // Suma en orden de camino y división por el número de caminos: (1 + 2 + 4) / 3, bit a bit.
    assertThat(PathAverages.mean(new double[] {1, 2, 4})).isEqualTo((1.0 + 2.0 + 4.0) / 3);
  }

  @Test
  void one_undefined_path_makes_the_mean_undefined() {
    assertThat(PathAverages.mean(new double[] {1, Double.NaN})).isNaN();
  }

  @Test
  void mean_by_lag() {
    double[] means =
        PathAverages.meanByLag(List.of(new double[] {0.1, 0.2}, new double[] {0.3, Double.NaN}));

    assertThat(means).hasSize(2);
    assertThat(means[0]).isEqualTo((0.1 + 0.3) / 2);
    assertThat(means[1]).isNaN();
  }
}
