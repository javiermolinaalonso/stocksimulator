package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class OptionStrikeGridTest {

  private static final LocalDate S = LocalDate.of(2026, 1, 15);
  private static final LocalDate ZERO = S;
  private static final LocalDate MONTH = LocalDate.of(2026, 2, 20);
  private static final LocalDate QUARTER = LocalDate.of(2026, 9, 18);
  private static final int SWEEP = 90_000;

  private static List<Double> range(long from, long to, long step) {
    List<Double> out = new ArrayList<>();
    for (long v = from; v <= to; v += step) {
      out.add((double) v);
    }
    return out;
  }

  private static List<Double> divided(List<Double> values, double divisor) {
    return values.stream().map(v -> v / divisor).toList();
  }

  @SafeVarargs
  private static List<Double> concat(List<Double>... parts) {
    List<Double> out = new ArrayList<>();
    for (List<Double> p : parts) {
      out.addAll(p);
    }
    return out;
  }

  private static List<Double> of(double... values) {
    List<Double> out = new ArrayList<>();
    for (double v : values) {
      out.add(v);
    }
    return out;
  }

  private static List<Double> strikes(double spot, LocalDate expiry) {
    return OptionStrikeGrid.strikes(spot, S, expiry);
  }

  @Test
  void zero_dte_is_dense_near_spot() {
    List<Double> grid = strikes(700, ZERO);
    assertThat(grid).contains(699.0, 671.0, 650.0, 665.0, 735.0, 630.0, 770.0);
    assertThat(grid).doesNotContain(651.0, 664.0, 736.0, 625.0, 775.0);
  }

  @Test
  void zero_dte_uses_step_1_within_5_percent_and_step_5_within_10_percent() {
    assertThat(strikes(700, ZERO))
        .hasSize(85)
        .containsExactlyElementsOf(
            concat(range(630, 660, 5), range(665, 735, 1), range(740, 770, 5)));
  }

  @Test
  void monthly_uses_step_5_within_10_percent_and_step_10_within_25_percent() {
    List<Double> grid = strikes(700, MONTH);
    assertThat(grid)
        .hasSize(49)
        .containsExactlyElementsOf(
            concat(range(530, 620, 10), range(630, 770, 5), range(780, 870, 10)));
    assertThat(grid).doesNotContain(525.0, 875.0);
  }

  @Test
  void quarterly_uses_step_10_within_20_percent_and_step_50_within_50_percent() {
    List<Double> grid = strikes(700, QUARTER);
    assertThat(grid)
        .hasSize(39)
        .containsExactlyElementsOf(
            concat(
                of(350, 400, 450, 500, 550), range(560, 840, 10), of(850, 900, 950, 1000, 1050)));
    assertThat(grid).contains(350.0, 1050.0);
  }

  static Stream<Arguments> offGridSpot() {
    return Stream.of(
        Arguments.of(ZERO, 84, concat(range(635, 665, 5), range(669, 738, 1), range(740, 770, 5))),
        Arguments.of(
            MONTH, 49, concat(range(530, 630, 10), range(635, 770, 5), range(780, 870, 10))),
        Arguments.of(
            QUARTER,
            37,
            concat(of(400, 450, 500, 550), range(570, 840, 10), of(850, 900, 950, 1000, 1050))));
  }

  @ParameterizedTest
  @MethodSource("offGridSpot")
  void spot_off_the_grid_has_non_integer_band_edges(
      LocalDate expiry, int size, List<Double> expected) {
    assertThat(strikes(703.4, expiry)).hasSize(size).containsExactlyElementsOf(expected);
  }

  static Stream<Arguments> scaledCases() {
    return Stream.of(
        Arguments.of(
            50.0,
            ZERO,
            61,
            concat(
                divided(range(450, 470, 5), 10.0),
                divided(range(475, 525, 1), 10.0),
                divided(range(530, 550, 5), 10.0))),
        Arguments.of(
            50.0,
            MONTH,
            35,
            concat(range(38, 44, 1), divided(range(450, 550, 5), 10.0), range(56, 62, 1))),
        Arguments.of(50.0, QUARTER, 27, concat(of(25, 30, 35), range(40, 60, 1), of(65, 70, 75))),
        Arguments.of(
            5000.0,
            ZERO,
            61,
            concat(range(4500, 4700, 50), range(4750, 5250, 10), range(5300, 5500, 50))),
        Arguments.of(
            5000.0,
            QUARTER,
            27,
            concat(of(2500, 3000, 3500), range(4000, 6000, 100), of(6500, 7000, 7500))));
  }

  @ParameterizedTest
  @MethodSource("scaledCases")
  void scales_steps_by_powers_of_ten(
      double spot, LocalDate expiry, int size, List<Double> expected) {
    assertThat(strikes(spot, expiry)).hasSize(size).containsExactlyElementsOf(expected);
  }

  @Test
  void scale_boundary_spot_100_uses_k_zero() {
    assertThat(strikes(100, ZERO))
        .hasSize(13)
        .containsExactlyElementsOf(concat(of(90, 95), range(96, 104, 1), of(105, 110)));
  }

  @Test
  void scale_boundary_spot_1000_moves_to_next_decade() {
    assertThat(strikes(1000, ZERO))
        .hasSize(13)
        .containsExactlyElementsOf(concat(of(900, 950), range(960, 1040, 10), of(1050, 1100)));
  }

  @Test
  void scale_boundary_spot_just_below_1000_stays_in_k_zero() {
    List<Double> grid = strikes(999.99, ZERO);
    assertThat(grid).hasSize(120);
    assertThat(grid.get(0)).isEqualTo(900.0);
    assertThat(grid.get(grid.size() - 1)).isEqualTo(1095.0);
  }

  @Test
  void scale_boundary_spot_just_below_100_moves_to_negative_decade() {
    List<Double> grid = strikes(99.99, ZERO);
    assertThat(grid).hasSize(120);
    assertThat(grid.get(0)).isEqualTo(90.0);
    assertThat(grid.get(grid.size() - 1)).isEqualTo(109.5);
  }

  @Test
  void tiny_spot_uses_exact_decimal_strikes() {
    List<Double> grid = strikes(0.5, ZERO);
    assertThat(grid).hasSize(61).contains(0.501, 0.525);
    assertThat(grid.get(0)).isEqualTo(0.45);
    assertThat(grid.get(grid.size() - 1)).isEqualTo(0.55);
  }

  static Stream<Arguments> powerOfTenCases() {
    Stream.Builder<Arguments> b = Stream.builder();
    for (int j : new int[] {-3, -1, 1, 3}) {
      for (LocalDate expiry : new LocalDate[] {ZERO, MONTH, QUARTER}) {
        b.add(Arguments.of(j, expiry));
      }
    }
    return b.build();
  }

  @ParameterizedTest
  @MethodSource("powerOfTenCases")
  void same_grid_up_to_a_power_of_ten(int j, LocalDate expiry) {
    List<Double> base = strikes(703.4, expiry);
    double factor = Math.pow(10, j);
    List<Double> scaled = strikes(703.4 * factor, expiry);
    assertThat(scaled).hasSameSizeAs(base);
    for (int i = 0; i < base.size(); i++) {
      assertThat(scaled.get(i)).isCloseTo(base.get(i) * factor, withinPercentage(1e-9));
    }
  }

  @Test
  void longer_tenor_never_has_more_strikes() {
    LocalDate sixMonths = S.plusMonths(6);
    List<Double> violations = new ArrayList<>();
    for (int i = 0; i < SWEEP; i++) {
      double spot = 100 + i / 100.0;
      int zero = strikes(spot, ZERO).size();
      int monthly = strikes(spot, sixMonths).size();
      int quarterly = strikes(spot, sixMonths.plusDays(1)).size();
      if (!(zero >= monthly && monthly >= quarterly)) {
        violations.add(spot);
      }
    }
    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(doubles = {700, 123.45, 50})
  void strike_count_never_grows_with_days_to_expiry(double spot) {
    int previous = Integer.MAX_VALUE;
    for (int d = 0; d <= 730; d++) {
      int size = strikes(spot, S.plusDays(d)).size();
      assertThat(size).as("d=%d", d).isLessThanOrEqualTo(previous);
      previous = size;
    }
  }

  @Test
  void same_input_same_output() {
    assertThat(strikes(703.4, MONTH)).isEqualTo(strikes(703.4, MONTH));
  }

  @Test
  void returns_an_unmodifiable_list() {
    List<Double> grid = strikes(700, MONTH);
    assertThatThrownBy(() -> grid.add(1.0)).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void holds_grid_invariants() {
    LocalDate[] expiries = {ZERO, MONTH, QUARTER};
    List<String> violations = new ArrayList<>();
    for (int i = 0; i < SWEEP; i++) {
      double spot = 100 + i / 100.0;
      for (LocalDate expiry : expiries) {
        List<Double> grid = strikes(spot, expiry);
        for (int n = 0; n < grid.size(); n++) {
          double k = grid.get(n);
          boolean increasing = n == 0 || k > grid.get(n - 1);
          if (!increasing || k <= 0 || Math.abs(k - spot) > 0.5 * spot) {
            violations.add(spot + "/" + expiry + "/" + k);
          }
        }
      }
    }
    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_spot(double spot) {
    assertThatThrownBy(() -> strikes(spot, MONTH))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("spot");
  }

  @Test
  void rejects_expiry_before_session() {
    assertThatThrownBy(() -> strikes(700, S.minusDays(1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_session() {
    assertThatThrownBy(() -> OptionStrikeGrid.strikes(700, null, MONTH))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_null_expiry() {
    assertThatThrownBy(() -> OptionStrikeGrid.strikes(700, S, null))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {1e-101, 1e-307, Double.MIN_VALUE, 1e101, 1e300, Double.MAX_VALUE})
  @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
  void rejects_spot_outside_the_supported_range(double spot) {
    for (LocalDate expiry : List.of(ZERO, MONTH, QUARTER)) {
      assertThatThrownBy(() -> strikes(spot, expiry))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining(String.valueOf(spot));
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {1e-100, 1e100})
  @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
  void accepts_the_range_bounds(double spot) {
    for (LocalDate expiry : List.of(ZERO, MONTH, QUARTER)) {
      List<Double> grid = strikes(spot, expiry);
      assertThat(grid).isNotEmpty().isSorted().doesNotHaveDuplicates();
      assertThat(grid).allSatisfy(strike -> assertThat(strike).isFinite().isPositive());
    }
  }
}
