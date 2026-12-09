package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.statistics.Histogram;
import com.simulator.domain.statistics.Moments;
import java.util.List;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class FrequencyHistogramTest {

  // Bordes de 0, 0,5 y 1 exactos en double; las cuotas son cocientes de enteros pequeños.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  // φ(0,5) = e^(−1/8) / √(2π): con ancho 0,5 y desviación 0,5, ancho · φ / sd = φ(±0,5).
  private static final double NORMAL_SHARE_AT_HALF_SIGMA = 0.3520653267642995;

  private static final List<double[]> TWO_PATHS =
      List.of(new double[] {0, 0, 0, 1}, new double[] {0, 0, 0.5, 1});

  private static List<Double> shares(FrequencyHistogram histogram) {
    return histogram.bins().stream().map(FrequencyBin::share).toList();
  }

  private static double[] gaussians(long seed, int n) {
    SeededRandomProvider random = new SeededRandomProvider(seed);
    return DoubleStream.generate(random::nextGaussian).limit(n).toArray();
  }

  @Test
  void max_bins_constant() {
    assertThat(FrequencyHistogram.MAX_BINS).isEqualTo(50);
  }

  @Test
  void pools_paths_with_common_edges() {
    // n = 4 por camino → Histogram.binCount(4, 50) = 2 tramos sobre [0, 1]. El 0,5 cae en un
    // borde interior y pasa al tramo de la derecha: 5 valores en [0, 0,5) y 3 en [0,5, 1].
    FrequencyHistogram histogram = FrequencyHistogram.of(TWO_PATHS, 0.5, 0.5);

    List<FrequencyBin> bins = histogram.bins();
    assertThat(bins).hasSize(2);
    assertThat(bins.get(0).lower()).isEqualTo(0.0);
    assertThat(bins.get(0).upper()).isEqualTo(0.5);
    assertThat(bins.get(1).lower()).isEqualTo(0.5);
    assertThat(bins.get(1).upper()).isEqualTo(1.0);
    assertThat(bins.get(0).share()).isCloseTo(5.0 / 8, TOLERANCE);
    assertThat(bins.get(1).share()).isCloseTo(3.0 / 8, TOLERANCE);
    assertThat(shares(histogram).stream().mapToDouble(Double::doubleValue).sum())
        .isCloseTo(1.0, TOLERANCE);
  }

  @Test
  void bin_count_follows_returns_per_path() {
    // 20 valores por camino → ⌈√20⌉ = 5 tramos; con los 40 juntos serían ⌈√40⌉ = 7.
    double[] first = IntStream.range(0, 20).asDoubleStream().toArray();
    double[] second = IntStream.range(20, 40).asDoubleStream().toArray();

    FrequencyHistogram histogram = FrequencyHistogram.of(List.of(first, second), 20, 10);

    assertThat(histogram.bins()).hasSize(Histogram.binCount(20, FrequencyHistogram.MAX_BINS));
    assertThat(histogram.bins()).hasSize(5);
  }

  @Test
  void normal_share_is_density_at_midpoint_times_width() {
    // Puntos medios 0,25 y 0,75 → z = ∓0,5; φ es simétrica, así que ambos tramos coinciden.
    FrequencyHistogram histogram = FrequencyHistogram.of(TWO_PATHS, 0.5, 0.5);

    assertThat(histogram.bins()).hasSize(2);
    assertThat(histogram.bins())
        .allSatisfy(bin ->
            assertThat(bin.normalShare())
                .isCloseTo(NORMAL_SHARE_AT_HALF_SIGMA, within(1e-15))
                .isCloseTo(
                    0.5 * Math.exp(-0.5 * 0.5 * 0.5) / Math.sqrt(2 * Math.PI) / 0.5,
                    within(1e-15)));
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0, Double.NaN})
  void normal_share_is_undefined_without_deviation(double standardDeviation) {
    FrequencyHistogram histogram = FrequencyHistogram.of(TWO_PATHS, 0.5, standardDeviation);

    assertThat(histogram.bins()).allSatisfy(bin -> assertThat(bin.normalShare()).isNaN());
    assertThat(shares(histogram)).containsExactly(5.0 / 8, 3.0 / 8);
  }

  static Stream<List<double[]>> noValues() {
    return Stream.of(List.of(), List.of(new double[0], new double[0]));
  }

  @ParameterizedTest
  @MethodSource("noValues")
  void no_values_no_bins(List<double[]> valuesPerPath) {
    assertThat(FrequencyHistogram.of(valuesPerPath, 0, 1).bins()).isEmpty();
  }

  @Test
  void large_gaussian_sample_matches_its_normal() {
    // 2 × 5000 gaussianas → 50 tramos de ancho w ≈ 7,6/50 ≈ 0,15. El ruido de muestreo de
    // Σ|share − p_j| vale ≈ √(2/π)·Σ√(p_j/N) ≈ √(2/π)·(2π)^(−1/4)·√(4π/w)/√N ≈ 0,046, con
    // desviación ≈ √((1 − 2/π)/N) ≈ 0,006; el error del punto medio es ≈ w²/24·∫|φ''| ≈ 0,001.
    // 0,08 está a ~5 desviaciones de lo esperado y aun así rechaza una normal sin multiplicar por
    // el ancho o descentrada media sigma (ambas dan > 0,3).
    double[] first = gaussians(7, 5000);
    double[] second = gaussians(8, 5000);
    Moments moments =
        Moments.of(DoubleStream.concat(DoubleStream.of(first), DoubleStream.of(second)).toArray());

    FrequencyHistogram histogram =
        FrequencyHistogram.of(
            List.of(first, second), moments.mean(), moments.sampleStandardDeviation());

    assertThat(histogram.bins()).hasSize(FrequencyHistogram.MAX_BINS);
    double distance =
        histogram.bins().stream()
            .mapToDouble(bin -> Math.abs(bin.share() - bin.normalShare()))
            .sum();
    assertThat(distance).isLessThan(0.08);
  }

  @Test
  void is_deterministic() {
    assertThat(FrequencyHistogram.of(TWO_PATHS, 0.5, 0.5))
        .isEqualTo(FrequencyHistogram.of(TWO_PATHS, 0.5, 0.5));
  }
}
