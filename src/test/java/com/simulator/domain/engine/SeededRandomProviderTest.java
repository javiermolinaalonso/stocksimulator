package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SeededRandomProviderTest {

  @Test
  void produces_the_same_sequence_for_the_same_seed() {
    List<Double> first = sample(new SeededRandomProvider(42L));
    List<Double> second = sample(new SeededRandomProvider(42L));

    assertThat(first).isEqualTo(second);
  }

  @Test
  void produces_a_different_sequence_for_a_different_seed() {
    List<Double> first = sample(new SeededRandomProvider(42L));
    List<Double> second = sample(new SeededRandomProvider(43L));

    assertThat(first).isNotEqualTo(second);
  }

  @Test
  void produces_uniform_values_in_unit_interval() {
    SeededRandomProvider random = new SeededRandomProvider(7L);

    assertThat(IntStream.range(0, 100).mapToObj(ignored -> random.nextDouble()))
        .allSatisfy(value -> assertThat(value).isBetween(0.0, 1.0));
  }

  @Test
  void produces_finite_gaussian_values() {
    SeededRandomProvider random = new SeededRandomProvider(7L);

    assertThat(IntStream.range(0, 100).mapToObj(ignored -> random.nextGaussian()))
        .allSatisfy(value -> assertThat(value).isFinite());
  }

  private static List<Double> sample(RandomProvider random) {
    return IntStream.range(0, 5)
        .mapToObj(ignored -> random.nextDouble() + random.nextGaussian())
        .toList();
  }
}
