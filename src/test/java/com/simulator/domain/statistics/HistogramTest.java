package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class HistogramTest {

  // Los bordes interiores salen de min + j·ancho en double (0.2 / 3 no es exacto); los valores
  // esperados son del orden de 0.1, así que 1e-12 deja margen de sobra al error de redondeo.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static List<Integer> counts(Histogram histogram) {
    return histogram.bins().stream().map(HistogramBin::count).toList();
  }

  private static List<Integer> positiveCounts(Histogram histogram) {
    return histogram.bins().stream().map(HistogramBin::positiveCount).toList();
  }

  private static void assertEdges(Histogram histogram, double... edges) {
    List<HistogramBin> bins = histogram.bins();
    assertThat(bins).hasSize(edges.length - 1);
    for (int j = 0; j < bins.size(); j++) {
      assertThat(bins.get(j).lower()).as("lower(%d)", j).isCloseTo(edges[j], TOLERANCE);
      assertThat(bins.get(j).upper()).as("upper(%d)", j).isCloseTo(edges[j + 1], TOLERANCE);
    }
  }

  private static List<Double> gaussianSample(int n) {
    SeededRandomProvider random = new SeededRandomProvider(11);
    return Stream.generate(random::nextGaussian).limit(n).toList();
  }

  // k = max(1, min(10, ceil(√n))): √2 = 1.41 → 2; √5 = 2.24 → 3; √10 = 3.16 → 4;
  // √50 = 7.07 → 8; √101 = 10.05 → 11, recortado al tope 10.
  @ParameterizedTest
  @CsvSource({"1, 1", "2, 2", "4, 2", "5, 3", "9, 3", "10, 4", "50, 8", "100, 10", "101, 10"})
  void bin_count_is_square_root_bounded(int n, int expected) {
    assertThat(Histogram.binCount(n)).isEqualTo(expected);
  }

  @Test
  void bin_count_rejects_zero_values() {
    assertThatThrownBy(() -> Histogram.binCount(0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void splits_range_into_equal_width_bins() {
    // n = 5 → k = 3; ancho = 0.20 / 3 = 0.0666…; posiciones (v − min)/ancho:
    // −0.10 → 0, −0.05 → 0.75, 0.0 → 1.5, 0.05 → 2.25, 0.10 → 3 (máximo, último tramo).
    Histogram histogram = Histogram.of(List.of(-0.10, -0.05, 0.0, 0.05, 0.10));

    assertEdges(histogram, -0.10, -0.1 / 3, 0.1 / 3, 0.10);
    assertThat(counts(histogram)).containsExactly(2, 1, 2);
    assertThat(positiveCounts(histogram)).containsExactly(0, 0, 2);
  }

  @Test
  void maximum_falls_in_last_bin() {
    // n = 4 → k = 2; ancho 1.5: [0, 1.5) = {0, 1} y [1.5, 3] = {2, 3}; 3 → posición 2 → tramo 1.
    Histogram histogram = Histogram.of(List.of(0.0, 1.0, 2.0, 3.0));

    assertEdges(histogram, 0.0, 1.5, 3.0);
    assertThat(counts(histogram)).containsExactly(2, 2);
  }

  @Test
  void value_on_inner_edge_goes_to_right_bin() {
    // n = 9 → k = 3; rango 9, ancho 3 (exacto en double): bordes 0, 3, 6, 9.
    // 3 y 6 caen justo en un borde interior y pasan al tramo de la derecha; 9 es el máximo.
    Histogram histogram = Histogram.of(List.of(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 9.0));

    assertEdges(histogram, 0.0, 3.0, 6.0, 9.0);
    assertThat(counts(histogram)).containsExactly(3, 3, 3);
  }

  @Test
  void bin_crossing_zero_counts_only_positive_values() {
    // n = 6 → k = ceil(2.449) = 3; rango 9, ancho 3: bordes −4, −1, 2, 5.
    // Tramo [−1, 2) = {−0.5, 0.5, 1.5}: cruza el 0, count 3 y positiveCount 2.
    Histogram histogram = Histogram.of(List.of(-4.0, -3.0, -0.5, 0.5, 1.5, 5.0));

    assertEdges(histogram, -4.0, -1.0, 2.0, 5.0);
    assertThat(counts(histogram)).containsExactly(2, 3, 1);
    assertThat(positiveCounts(histogram)).containsExactly(0, 2, 1);
  }

  @Test
  void all_negative_values_have_no_positive_count() {
    // n = 4 → k = 2; rango 6, ancho 3: [−8, −5) = {−8, −6} y [−5, −2] = {−4, −2}.
    Histogram histogram = Histogram.of(List.of(-8.0, -6.0, -4.0, -2.0));

    assertEdges(histogram, -8.0, -5.0, -2.0);
    assertThat(counts(histogram)).containsExactly(2, 2);
    assertThat(positiveCounts(histogram)).containsExactly(0, 0);
  }

  @Test
  void identical_values_form_a_single_bin() {
    // Ancho cero: no se divide entre 0; un único tramo cerrado [0.02, 0.02].
    assertThat(Histogram.of(List.of(0.02, 0.02, 0.02)))
        .isEqualTo(new Histogram(List.of(new HistogramBin(0.02, 0.02, 3, 3))));
  }

  @Test
  void single_value_forms_a_single_bin() {
    assertThat(Histogram.of(List.of(-0.05)))
        .isEqualTo(new Histogram(List.of(new HistogramBin(-0.05, -0.05, 1, 0))));
  }

  @Test
  void zero_is_not_positive() {
    // n = 3 → k = 2; ancho 0.05: [0, 0.05) = {0, 0} y [0.05, 0.1] = {0.1}. El 0 no es beneficio.
    Histogram histogram = Histogram.of(List.of(0.0, 0.0, 0.1));

    assertThat(counts(histogram)).containsExactly(2, 1);
    assertThat(positiveCounts(histogram).stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
  }

  @Test
  void does_not_depend_on_input_order() {
    List<Double> values = List.of(-4.0, -3.0, -0.5, 0.5, 1.5, 5.0);
    List<Double> reversed = new ArrayList<>(values);
    Collections.reverse(reversed);
    List<Double> shuffled = List.of(0.5, 5.0, -3.0, 1.5, -4.0, -0.5);

    Histogram reference = Histogram.of(values);

    // equals sin tolerancia: mismos bordes bit a bit y mismos recuentos.
    assertThat(Histogram.of(reversed)).isEqualTo(reference);
    assertThat(Histogram.of(shuffled)).isEqualTo(reference);
  }

  @Test
  void is_deterministic_for_seeded_sample() {
    assertThat(Histogram.of(gaussianSample(100))).isEqualTo(Histogram.of(gaussianSample(100)));
  }

  @ParameterizedTest
  @CsvSource({"1, 1", "4, 2", "50, 8", "100, 10"})
  void bins_partition_seeded_gaussian_sample(int n, int expectedBins) {
    List<Double> values = gaussianSample(n);
    double min = values.stream().mapToDouble(Double::doubleValue).min().orElseThrow();
    double max = values.stream().mapToDouble(Double::doubleValue).max().orElseThrow();

    List<HistogramBin> bins = Histogram.of(values).bins();

    assertThat(bins).hasSize(expectedBins);
    assertThat(bins.stream().mapToInt(HistogramBin::count).sum()).isEqualTo(n);
    assertThat(bins.getFirst().lower()).isEqualTo(min);
    assertThat(bins.getLast().upper()).isEqualTo(max);
    for (int j = 0; j + 1 < bins.size(); j++) {
      assertThat(bins.get(j).upper()).as("upper(%d)", j).isEqualTo(bins.get(j + 1).lower());
    }
    assertThat(bins).allSatisfy(bin -> assertThat(bin.positiveCount()).isBetween(0, bin.count()));
  }

  // k = min(máximo, ceil(√n)): √2519 = 50.19 → 51, recortado a 50; √252 = 15.87 → 16;
  // √20 = 4.47 → 5; √1 → 1.
  @ParameterizedTest
  @CsvSource({"2519, 50, 50", "252, 50, 16", "20, 50, 5", "1, 50, 1"})
  void bin_count_with_custom_maximum(int n, int maxBins, int expected) {
    assertThat(Histogram.binCount(n, maxBins)).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void bin_count_rejects_non_positive_maximum(int maxBins) {
    assertThatThrownBy(() -> Histogram.binCount(10, maxBins))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void bin_count_with_custom_maximum_rejects_zero_values() {
    assertThatThrownBy(() -> Histogram.binCount(0, 50))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 99, 2519})
  void default_bin_count_keeps_its_maximum_of_ten(int n) {
    assertThat(Histogram.binCount(n)).isEqualTo(Histogram.binCount(n, Histogram.MAX_BINS));
  }

  @Test
  void splits_into_the_requested_number_of_bins() {
    // 4 tramos de ancho 1 (exacto): 3 cae en el borde interior y pasa a la derecha; 4 es el máximo.
    Histogram histogram = Histogram.of(List.of(0.0, 1.0, 2.0, 3.0, 4.0), 4);

    assertEdges(histogram, 0.0, 1.0, 2.0, 3.0, 4.0);
    assertThat(counts(histogram)).containsExactly(1, 1, 1, 2);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 4, 50, 100})
  void default_histogram_uses_the_default_bin_count(int n) {
    List<Double> values = gaussianSample(n);

    assertThat(Histogram.of(values)).isEqualTo(Histogram.of(values, Histogram.binCount(n)));
  }

  @Test
  void identical_values_form_a_single_bin_whatever_is_requested() {
    assertThat(Histogram.of(List.of(2.0, 2.0, 2.0), 5))
        .isEqualTo(new Histogram(List.of(new HistogramBin(2.0, 2.0, 3, 3))));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejects_non_positive_bin_count(int bins) {
    assertThatThrownBy(() -> Histogram.of(List.of(0.0, 1.0, 2.0), bins))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void custom_bin_count_rejects_non_finite_values(double nonFinite) {
    assertThatThrownBy(() -> Histogram.of(List.of(1.0, nonFinite, 2.0), 5))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_empty_values() {
    assertThatThrownBy(() -> Histogram.of(List.of())).isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_values(double nonFinite) {
    assertThatThrownBy(() -> Histogram.of(List.of(1.0, nonFinite, 2.0)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
