package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MomentsTest {

  // Valores de orden 1 obtenidos con unas pocas sumas y una potencia: el error de redondeo queda
  // muy por debajo de 1e-12.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static void assertShapeNotComputable(Moments moments) {
    assertThat(moments.skewness()).as("skewness").isNaN();
    assertThat(moments.kurtosis()).as("kurtosis").isNaN();
  }

  @Test
  void moments_of_a_skewed_sample() {
    // Desviaciones −3, −2, −1, 0, 6: Σd² = 50, Σd³ = 180, Σd⁴ = 1394.
    // m2 = 10, m3 = 36, m4 = 278,8 → asimetría 36 / 10^1,5 y curtosis 278,8 / 100.
    Moments moments = Moments.of(new double[] {1, 2, 3, 4, 10});

    assertThat(moments.count()).isEqualTo(5);
    assertThat(moments.mean()).isCloseTo(4.0, TOLERANCE);
    assertThat(moments.sampleVariance()).isCloseTo(12.5, TOLERANCE);
    assertThat(moments.sampleStandardDeviation()).isCloseTo(3.5355339059327378, TOLERANCE);
    assertThat(moments.skewness()).isCloseTo(1.1384199576606167, TOLERANCE);
    assertThat(moments.kurtosis()).isCloseTo(2.788, TOLERANCE);
  }

  @Test
  void moments_of_a_symmetric_sample() {
    // Σd² = 10, Σd⁴ = 34: m2 = 2, m4 = 6,8 → curtosis 6,8 / 4 = 1,7.
    Moments moments = Moments.of(new double[] {-2, -1, 0, 1, 2});

    assertThat(moments.mean()).isCloseTo(0.0, TOLERANCE);
    assertThat(moments.sampleVariance()).isCloseTo(2.5, TOLERANCE);
    assertThat(moments.skewness()).isCloseTo(0.0, TOLERANCE);
    assertThat(moments.kurtosis()).isCloseTo(1.7, TOLERANCE);
  }

  @Test
  void empty_sample_is_not_computable() {
    Moments moments = Moments.of(new double[0]);

    assertThat(moments.count()).isZero();
    assertThat(moments.mean()).isNaN();
    assertThat(moments.sampleVariance()).isNaN();
    assertThat(moments.sampleStandardDeviation()).isNaN();
    assertShapeNotComputable(moments);
  }

  @Test
  void single_value_has_mean_only() {
    Moments moments = Moments.of(new double[] {5});

    assertThat(moments.count()).isEqualTo(1);
    assertThat(moments.mean()).isEqualTo(5.0);
    assertThat(moments.sampleVariance()).isNaN();
    assertThat(moments.sampleStandardDeviation()).isNaN();
    assertShapeNotComputable(moments);
  }

  @Test
  void constant_sample_has_zero_deviation_and_no_shape() {
    // m2 = 0: asimetría y curtosis dividirían entre 0 (CA-9).
    Moments moments = Moments.of(new double[] {3, 3, 3});

    assertThat(moments.mean()).isEqualTo(3.0);
    assertThat(moments.sampleVariance()).isZero();
    assertThat(moments.sampleStandardDeviation()).isZero();
    assertShapeNotComputable(moments);
  }

  @Test
  void two_values_have_deviation_and_shape() {
    // Serie mínima con dispersión: d = ±1, m2 = 1, m3 = 0, m4 = 1 → varianza 2, curtosis 1.
    Moments moments = Moments.of(new double[] {1, 3});

    assertThat(moments.sampleVariance()).isCloseTo(2.0, TOLERANCE);
    assertThat(moments.sampleStandardDeviation()).isCloseTo(Math.sqrt(2.0), TOLERANCE);
    assertThat(moments.skewness()).isCloseTo(0.0, TOLERANCE);
    assertThat(moments.kurtosis()).isCloseTo(1.0, TOLERANCE);
  }

  @Test
  void gaussian_sample_has_normal_shape() {
    // Errores típicos con n = 200 000: √(6/n) = 0,0055 en la asimetría y √(24/n) = 0,011 en la
    // curtosis; las tolerancias son unos 5 errores típicos. La curtosis no es en exceso: vale 3.
    SeededRandomProvider random = new SeededRandomProvider(42);
    double[] values = new double[200_000];
    for (int i = 0; i < values.length; i++) {
      values[i] = random.nextGaussian();
    }

    Moments moments = Moments.of(values);

    assertThat(moments.skewness()).isCloseTo(0.0, within(0.03));
    assertThat(moments.kurtosis()).isCloseTo(3.0, within(0.05));
  }

  @Test
  void does_not_modify_the_input() {
    double[] values = {10, 1, 4, 3, 2};
    double[] copy = values.clone();

    Moments.of(values);

    assertThat(values).containsExactly(copy);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void non_finite_value_makes_dispersion_and_shape_not_computable(double nonFinite) {
    // Sin validación propia: la aritmética IEEE propaga el valor y d = ∞ − ∞ da NaN.
    Moments moments = Moments.of(new double[] {1, nonFinite, 2});

    assertThat(moments.count()).isEqualTo(3);
    assertThat(Double.isFinite(moments.mean())).isFalse();
    assertThat(moments.sampleVariance()).isNaN();
    assertThat(moments.sampleStandardDeviation()).isNaN();
    assertShapeNotComputable(moments);
  }
}
