package com.simulator.domain.rates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.rates.RateCurve.Node;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class RateCurveTest {

  private static final double TOL = 1e-15;

  private static RateCurve reference() {
    return RateCurve.of(List.of(new Node(0.25, 0.04), new Node(5.0, 0.05)));
  }

  @Test
  void flat_below_the_first_node() {
    RateCurve c = reference();
    assertThat(c.rate(0.0)).isEqualTo(0.04);
    assertThat(c.rate(0.1)).isEqualTo(0.04);
    assertThat(c.rate(0.25)).isEqualTo(0.04);
  }

  @Test
  void flat_above_the_last_node() {
    RateCurve c = reference();
    assertThat(c.rate(5.0)).isEqualTo(0.05);
    assertThat(c.rate(7.0)).isEqualTo(0.05);
    assertThat(c.rate(30.0)).isEqualTo(0.05);
  }

  @Test
  void linear_between_nodes() {
    RateCurve c = reference();
    assertThat(c.rate(2.625)).isCloseTo(0.045, within(TOL));
    assertThat(c.rate(1.0)).isCloseTo(0.04 + 0.01 * 0.75 / 4.75, within(TOL));
    assertThat(c.rate(1.0)).isCloseTo(0.041578947368421, within(1e-14));
  }

  @Test
  void market_curve_of_the_feature() {
    RateCurve c =
        RateCurve.of(
            List.of(
                new Node(91.0 / 365.0, 0.04354889381879181833),
                new Node(5.0, 0.04619243415525643296)));
    assertThat(c.rate(1.0)).isCloseTo(0.04396661587887907577, within(TOL));
    assertThat(c.rate(2.0)).isCloseTo(0.04452307044797341506, within(TOL));
  }

  @Test
  void interpolates_in_the_second_segment_of_a_three_node_curve() {
    RateCurve c =
        RateCurve.of(List.of(new Node(0.25, 0.04), new Node(1.0, 0.05), new Node(5.0, 0.06)));
    assertThat(c.rate(3.0)).isCloseTo(0.05 + 0.01 * (2.0 / 4.0), within(TOL));
    assertThat(c.rate(0.6)).isCloseTo(0.04 + 0.01 * (0.35 / 0.75), within(TOL));
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0, 1.0 / 365.0, 1.0, 10.0})
  void flat_curve_is_the_same_rate_everywhere(double years) {
    assertThat(RateCurve.flat(0.04).rate(years)).isEqualTo(0.04);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0, 1.0, 5.0, 100.0})
  void single_node_is_flat(double years) {
    assertThat(RateCurve.of(List.of(new Node(5.0, 0.03))).rate(years)).isEqualTo(0.03);
  }

  @Test
  void nodes_are_sorted_by_tenor() {
    RateCurve c =
        RateCurve.of(List.of(new Node(5.0, 0.05), new Node(0.25, 0.04), new Node(1.0, 0.045)));
    assertThat(c.nodes())
        .containsExactly(new Node(0.25, 0.04), new Node(1.0, 0.045), new Node(5.0, 0.05));
  }

  @Test
  void nodes_are_an_immutable_copy() {
    List<Node> source = new ArrayList<>(List.of(new Node(0.25, 0.04), new Node(5.0, 0.05)));
    RateCurve c = RateCurve.of(source);
    source.add(new Node(10.0, 0.09));
    source.set(0, new Node(0.5, 0.01));
    assertThat(c.nodes()).containsExactly(new Node(0.25, 0.04), new Node(5.0, 0.05));
    assertThatThrownBy(() -> c.nodes().add(new Node(9.0, 0.06)))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void equal_nodes_equal_curves() {
    RateCurve a = reference();
    RateCurve b = RateCurve.of(List.of(new Node(5.0, 0.05), new Node(0.25, 0.04)));
    assertThat(a).isEqualTo(b);
    assertThat(a.hashCode()).isEqualTo(b.hashCode());
  }

  static Stream<List<Node>> invalidNodes() {
    return Stream.of(
        List.of(),
        List.of(new Node(0.0, 0.04)),
        List.of(new Node(-1.0, 0.04)),
        List.of(new Node(Double.NaN, 0.04)),
        List.of(new Node(Double.POSITIVE_INFINITY, 0.04)),
        List.of(new Node(1.0, Double.NaN)),
        List.of(new Node(1.0, Double.POSITIVE_INFINITY)),
        List.of(new Node(1.0, 0.04), new Node(1.0, 0.05)));
  }

  @ParameterizedTest
  @MethodSource("invalidNodes")
  void rejects_invalid_nodes(List<Node> nodes) {
    assertThatThrownBy(() -> RateCurve.of(nodes)).isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.001, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_years(double years) {
    RateCurve c = reference();
    assertThatThrownBy(() -> c.rate(years)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_nodes() {
    assertThatThrownBy(() -> RateCurve.of(null)).isInstanceOf(NullPointerException.class);
  }
}
