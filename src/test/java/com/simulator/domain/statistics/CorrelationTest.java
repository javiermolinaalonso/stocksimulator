package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CorrelationTest {

  // Cocientes de orden 1 con sumas de pocos términos: el redondeo queda muy por debajo de 1e-12.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static final double[] ONE_TO_FIVE = {1, 2, 3, 4, 5};

  private static double[] gaussian(long seed, int n) {
    SeededRandomProvider random = new SeededRandomProvider(seed);
    double[] values = new double[n];
    for (int i = 0; i < n; i++) {
      values[i] = random.nextGaussian();
    }
    return values;
  }

  @Test
  void requires_five_pairs() {
    assertThat(Correlation.MIN_PAIRS).isEqualTo(5);
  }

  @Test
  void pearson_of_linear_series_is_one() {
    assertThat(Correlation.pearson(ONE_TO_FIVE, new double[] {2, 4, 6, 8, 10}))
        .isCloseTo(1.0, TOLERANCE);
    assertThat(Correlation.pearson(ONE_TO_FIVE, new double[] {-2, -4, -6, -8, -10}))
        .isCloseTo(-1.0, TOLERANCE);
  }

  @ParameterizedTest
  @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8})
  void pearson_never_leaves_the_unit_interval(long seed) {
    // y = 0,1·x + 0,3 no es exacto en double: Sxy / √(Sxx·Syy) puede salir 1,0000000000000002 si
    // no se acota.
    double[] x = gaussian(seed, 50);
    double[] up = new double[x.length];
    double[] down = new double[x.length];
    for (int i = 0; i < x.length; i++) {
      up[i] = 0.1 * x[i] + 0.3;
      down[i] = -0.1 * x[i] + 0.3;
    }

    assertThat(Correlation.pearson(x, up)).isBetween(-1.0, 1.0).isCloseTo(1.0, TOLERANCE);
    assertThat(Correlation.pearson(x, down)).isBetween(-1.0, 1.0).isCloseTo(-1.0, TOLERANCE);
  }

  @Test
  void pearson_of_known_pairs() {
    // Desviaciones x: −2, −1, 0, 1, 2; y (media 3): −1, −2, 1, 0, 2 → Sxy 8, Sxx 10, Syy 10.
    assertThat(Correlation.pearson(ONE_TO_FIVE, new double[] {2, 1, 4, 3, 5}))
        .isCloseTo(0.8, TOLERANCE);
  }

  @Test
  void pearson_needs_variance_in_both_series() {
    double[] constant = {7, 7, 7, 7, 7};

    assertThat(Correlation.pearson(ONE_TO_FIVE, constant)).isNaN();
    assertThat(Correlation.pearson(constant, ONE_TO_FIVE)).isNaN();
  }

  @Test
  void pearson_needs_five_pairs() {
    assertThat(Correlation.pearson(new double[] {1, 2, 3, 4}, new double[] {2, 1, 4, 3})).isNaN();
    assertThat(Correlation.pearson(ONE_TO_FIVE, new double[] {2, 1, 4, 3, 5})).isFinite();
  }

  @Test
  void pearson_of_empty_series_is_not_computable() {
    assertThat(Correlation.pearson(new double[0], new double[0])).isNaN();
  }

  @Test
  void pearson_rejects_different_lengths() {
    assertThatThrownBy(() -> Correlation.pearson(ONE_TO_FIVE, new double[] {1, 2, 3, 4, 5, 6}))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void pearson_with_a_non_finite_value_is_not_computable(double nonFinite) {
    assertThat(Correlation.pearson(ONE_TO_FIVE, new double[] {2, 1, nonFinite, 3, 5})).isNaN();
  }

  @Test
  void autocorrelation_of_a_trend() {
    // Media 3,5; desviaciones ±0,5, ±1,5, ±2,5. Retardo 1: 3,75 + 0,75 − 0,25 + 0,75 + 3,75 = 8,75
    // sobre Σd² = 17,5. Retardo 2 deja 4 pares, menos de MIN_PAIRS.
    double[] trend = {1, 2, 3, 4, 5, 6};

    assertThat(Correlation.autocorrelation(trend, 1)).isCloseTo(0.5, TOLERANCE);
    assertThat(Correlation.autocorrelation(trend, 2)).isNaN();
  }

  @Test
  void autocorrelation_of_an_alternating_series() {
    // Media 0, Σd² = 6; los 5 productos con retardo 1 valen −1.
    assertThat(Correlation.autocorrelation(new double[] {1, -1, 1, -1, 1, -1}, 1))
        .isCloseTo(-5.0 / 6.0, TOLERANCE);
  }

  @Test
  void autocorrelation_of_a_constant_series_is_not_computable() {
    assertThat(Correlation.autocorrelation(new double[] {4, 4, 4, 4, 4, 4, 4}, 1)).isNaN();
  }

  // CA-9: el retardo k necesita k + 5 valores; con 24 rendimientos el retardo 20 no se calcula.
  @ParameterizedTest
  @CsvSource({"25, 20, true", "24, 20, false", "6, 1, true", "5, 1, false"})
  void autocorrelation_needs_lag_plus_five_values(int length, int lag, boolean computable) {
    double autocorrelation = Correlation.autocorrelation(gaussian(7, length), lag);

    if (computable) {
      assertThat(autocorrelation).isFinite().isBetween(-1.0, 1.0);
    } else {
      assertThat(autocorrelation).isNaN();
    }
  }

  @Test
  void autocorrelation_of_an_empty_series_is_not_computable() {
    assertThat(Correlation.autocorrelation(new double[0], 1)).isNaN();
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void autocorrelation_with_a_non_finite_value_is_not_computable(double nonFinite) {
    assertThat(Correlation.autocorrelation(new double[] {1, 2, nonFinite, 4, 5, 6}, 1)).isNaN();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void autocorrelation_rejects_non_positive_lags(int lag) {
    assertThatThrownBy(() -> Correlation.autocorrelation(new double[] {1, 2, 3, 4, 5, 6}, lag))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void does_not_modify_the_input() {
    double[] x = {3, 1, 4, 1, 5, 9};
    double[] y = {2, 7, 1, 8, 2, 8};
    double[] xCopy = x.clone();
    double[] yCopy = y.clone();

    Correlation.pearson(x, y);
    Correlation.autocorrelation(x, 1);

    assertThat(x).containsExactly(xCopy);
    assertThat(y).containsExactly(yCopy);
  }
}
