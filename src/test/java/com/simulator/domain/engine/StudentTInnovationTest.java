package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.statistics.Moments;
import com.simulator.support.SequenceRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class StudentTInnovationTest {

  private static final long SEED = 42;
  private static final int N = 200_000;
  private static final double POLAR_VALUE_NU_4 =
      0.5 * Math.sqrt(4 * (Math.pow(0.5, -0.5) - 1) / 0.5) * Math.sqrt(2.0 / 4);

  @ParameterizedTest
  @ValueSource(
      doubles = {2.0, 1.5, 0, -3, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_degrees_of_freedom_not_above_two(double degreesOfFreedom) {
    assertThatThrownBy(() -> new StudentTInnovation(degreesOfFreedom))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {2.0001, 100})
  void accepts_degrees_of_freedom_above_two(double degreesOfFreedom) {
    assertThatCode(() -> new StudentTInnovation(degreesOfFreedom)).doesNotThrowAnyException();
  }

  @ParameterizedTest
  @CsvSource({"0.75, 0.75, 1", "0.25, 0.25, -1"})
  void draws_from_the_polar_method(double first, double second, int sign) {
    double value = new StudentTInnovation(4).next(new SequenceRandom(first, second));

    assertThat(POLAR_VALUE_NU_4).isCloseTo(0.6436, within(1e-4));
    assertThat(value).isCloseTo(sign * POLAR_VALUE_NU_4, within(1e-12));
  }

  @Test
  void rejects_points_outside_the_unit_disk() {
    double value = new StudentTInnovation(4).next(new SequenceRandom(0.99, 0.99, 0.75, 0.75));

    assertThat(value).isCloseTo(POLAR_VALUE_NU_4, within(1e-12));
  }

  @Test
  void rejects_the_origin() {
    double value = new StudentTInnovation(4).next(new SequenceRandom(0.5, 0.5, 0.75, 0.75));

    assertThat(value).isCloseTo(POLAR_VALUE_NU_4, within(1e-12));
  }

  @Test
  void same_seed_gives_the_same_sequence() {
    StudentTInnovation innovation = new StudentTInnovation(7);
    RandomProvider first = new SeededRandomProvider(SEED);
    RandomProvider second = new SeededRandomProvider(SEED);

    for (int i = 0; i < 10_000; i++) {
      assertThat(Double.doubleToLongBits(innovation.next(first)))
          .isEqualTo(Double.doubleToLongBits(innovation.next(second)));
    }
  }

  @Test
  void is_standardized_to_unit_variance() {
    // ET de la media 1/sqrt(n) = 0,0022; ET de la varianza sqrt(3/n) = 0,0039 (curtosis 4).
    Moments moments = Moments.of(draw(10, N));

    assertThat(moments.mean()).isCloseTo(0, within(0.01));
    assertThat(moments.sampleVariance()).isCloseTo(1, within(0.02));
  }

  @ParameterizedTest
  @CsvSource({"5, 2.5706, 0.05, 0.0025", "5, 4.0321, 0.01, 0.0011", "30, 2.0423, 0.05, 0.0025"})
  void tail_frequency_matches_the_student_quantiles(
      double degreesOfFreedom, double quantile, double expected, double tolerance) {
    double threshold = quantile * Math.sqrt((degreesOfFreedom - 2) / degreesOfFreedom);

    long beyond = 0;
    for (double z : draw(degreesOfFreedom, N)) {
      if (Math.abs(z) > threshold) {
        beyond++;
      }
    }

    assertThat((double) beyond / N).isCloseTo(expected, within(tolerance));
  }

  @Test
  void is_symmetric() {
    long negatives = 0;
    for (double z : draw(7, N)) {
      if (z < 0) {
        negatives++;
      }
    }

    assertThat((double) negatives / N).isCloseTo(0.5, within(0.006));
  }

  @Test
  void tails_get_heavier_as_degrees_of_freedom_drop() {
    double kurtosis6 = Moments.of(draw(6, N)).kurtosis();
    double kurtosis10 = Moments.of(draw(10, N)).kurtosis();
    double kurtosis30 = Moments.of(draw(30, N)).kurtosis();

    assertThat(kurtosis6).isGreaterThan(kurtosis10);
    assertThat(kurtosis10).isGreaterThan(kurtosis30);
    assertThat(kurtosis30).isGreaterThan(3);
  }

  private static double[] draw(double degreesOfFreedom, int count) {
    StudentTInnovation innovation = new StudentTInnovation(degreesOfFreedom);
    RandomProvider random = new SeededRandomProvider(SEED);
    double[] values = new double[count];
    for (int i = 0; i < count; i++) {
      values[i] = innovation.next(random);
    }
    return values;
  }
}
