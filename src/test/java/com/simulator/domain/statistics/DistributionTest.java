package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DistributionTest {

  // La posición (n − 1)·p no es exacta en double (3 · 0.05 = 0.15000000000000002), así que
  // 1.15 puede salir como 1.1500000000000001; los valores esperados están en torno a 1.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  // Ordenados: [-0.2, 0.0, 0.1, 0.3, 0.4]; n = 5, suma = 0.6.
  private static final List<Double> UNSORTED = List.of(0.3, -0.2, 0.4, 0.0, 0.1);

  private static void assertDistribution(
      Distribution actual,
      double mean,
      double median,
      double p5,
      double p95,
      double worst,
      double best) {
    assertThat(actual.mean()).as("mean").isCloseTo(mean, TOLERANCE);
    assertThat(actual.median()).as("median").isCloseTo(median, TOLERANCE);
    assertThat(actual.p5()).as("p5").isCloseTo(p5, TOLERANCE);
    assertThat(actual.p95()).as("p95").isCloseTo(p95, TOLERANCE);
    assertThat(actual.worst()).as("worst").isCloseTo(worst, TOLERANCE);
    assertThat(actual.best()).as("best").isCloseTo(best, TOLERANCE);
  }

  // Valores de PERCENTIL.INC de Excel sobre [1, 2, 3, 4] (n par): pos = 3·p.
  @ParameterizedTest
  @CsvSource({"0.0, 1.0", "0.05, 1.15", "0.5, 2.5", "0.95, 3.85", "1.0, 4.0"})
  void percentile_interpolates_linearly_like_percentil_inc(double p, double expected) {
    assertThat(Distribution.percentile(new double[] {1, 2, 3, 4}, p))
        .isCloseTo(expected, TOLERANCE);
  }

  // [10, 20, 30, 40, 50] (n impar): pos = 4·p cae en índices enteros 1 y 2.
  @ParameterizedTest
  @CsvSource({"0.25, 20.0", "0.5, 30.0"})
  void percentile_hits_exact_positions(double p, double expected) {
    assertThat(Distribution.percentile(new double[] {10, 20, 30, 40, 50}, p))
        .isCloseTo(expected, TOLERANCE);
  }

  @Test
  void summarizes_unsorted_values() {
    Distribution distribution = Distribution.of(UNSORTED, Orientation.HIGHER_IS_BETTER);

    // mean = 0.6 / 5; median = v[2]; p5: pos 0.2 → -0.2 + 0.2·0.2; p95: pos 3.8 → 0.3 + 0.8·0.1.
    assertDistribution(distribution, 0.12, 0.1, -0.16, 0.38, -0.2, 0.4);
  }

  @Test
  void result_does_not_depend_on_input_order() {
    Distribution reference = Distribution.of(UNSORTED, Orientation.HIGHER_IS_BETTER);

    List<List<Double>> orders = permutations(UNSORTED);

    assertThat(orders).hasSize(120);
    // equals sin tolerancia: la media debe sumarse en orden ascendente (bit a bit).
    assertThat(orders)
        .allSatisfy(order ->
            assertThat(Distribution.of(order, Orientation.HIGHER_IS_BETTER)).isEqualTo(reference));
  }

  @Test
  void lower_is_better_swaps_worst_and_best() {
    Distribution distribution =
        Distribution.of(List.of(0.1, 0.3, 0.2), Orientation.LOWER_IS_BETTER);

    // Ordenados [0.1, 0.2, 0.3]: p5 pos 0.1 → 0.11; p95 pos 1.9 → 0.29. Solo cambian peor/mejor.
    assertDistribution(distribution, 0.2, 0.2, 0.11, 0.29, 0.3, 0.1);
  }

  @Test
  void single_value_gives_that_value_everywhere() {
    assertThat(Distribution.of(List.of(0.07), Orientation.HIGHER_IS_BETTER))
        .isEqualTo(new Distribution(0.07, 0.07, 0.07, 0.07, 0.07, 0.07));
  }

  @Test
  void identical_values_give_that_value_everywhere() {
    assertThat(Distribution.of(List.of(5.0, 5.0, 5.0), Orientation.LOWER_IS_BETTER))
        .isEqualTo(new Distribution(5, 5, 5, 5, 5, 5));
  }

  @Test
  void does_not_mutate_input() {
    List<Double> values = new ArrayList<>(UNSORTED);

    Distribution.of(values, Orientation.HIGHER_IS_BETTER);

    assertThat(values).containsExactlyElementsOf(UNSORTED);
  }

  @Test
  void rejects_empty_values() {
    assertThatThrownBy(() -> Distribution.of(List.of(), Orientation.HIGHER_IS_BETTER))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_values(double nonFinite) {
    assertThatThrownBy(
            () -> Distribution.of(List.of(1.0, nonFinite, 2.0), Orientation.HIGHER_IS_BETTER))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, 1.01})
  void percentile_rejects_p_outside_unit_interval(double p) {
    assertThatThrownBy(() -> Distribution.percentile(new double[] {1, 2, 3, 4}, p))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // Mismo contrato que Distribution.of: entrada vacía → IllegalArgumentException con su mensaje.
  @ParameterizedTest
  @ValueSource(doubles = {0.0, 0.5, 1.0})
  void percentile_rejects_empty_values(double p) {
    assertThatThrownBy(() -> Distribution.percentile(new double[0], p))
        .isExactlyInstanceOf(IllegalArgumentException.class)
        .hasMessage("values must not be empty");
  }

  // Con n = 1 la posición es 0·p = 0 y no hay interpolación: igualdad exacta, sin tolerancia.
  @ParameterizedTest
  @ValueSource(doubles = {0.0, 0.05, 0.5, 0.95, 1.0})
  void percentile_of_single_value_is_that_value(double p) {
    assertThat(Distribution.percentile(new double[] {7}, p)).isEqualTo(7.0);
  }

  @Test
  void statistics_are_ordered_for_seeded_gaussian_sample() {
    SeededRandomProvider random = new SeededRandomProvider(7);
    List<Double> values = Stream.generate(random::nextGaussian).limit(100).toList();

    Distribution d = Distribution.of(values, Orientation.HIGHER_IS_BETTER);

    assertThat(d.worst()).isLessThanOrEqualTo(d.p5());
    assertThat(d.p5()).isLessThanOrEqualTo(d.median());
    assertThat(d.median()).isLessThanOrEqualTo(d.p95());
    assertThat(d.p95()).isLessThanOrEqualTo(d.best());
    assertThat(d.mean()).isBetween(d.worst(), d.best());
  }

  private static List<List<Double>> permutations(List<Double> values) {
    if (values.isEmpty()) {
      return List.of(List.of());
    }
    List<List<Double>> result = new ArrayList<>();
    for (int i = 0; i < values.size(); i++) {
      List<Double> rest = new ArrayList<>(values);
      Double head = rest.remove(i);
      for (List<Double> tail : permutations(rest)) {
        List<Double> permutation = new ArrayList<>();
        permutation.add(head);
        permutation.addAll(tail);
        result.add(permutation);
      }
    }
    return result;
  }
}
