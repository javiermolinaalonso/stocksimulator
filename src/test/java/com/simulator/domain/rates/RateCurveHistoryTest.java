package com.simulator.domain.rates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RateCurveHistoryTest {

  private static final double FALLBACK = 0.04;
  private static final LocalDate D13 = LocalDate.of(2026, 12, 13);
  private static final LocalDate D14 = LocalDate.of(2026, 12, 14);
  private static final LocalDate D15 = LocalDate.of(2026, 12, 15);
  private static final LocalDate D16 = LocalDate.of(2026, 12, 16);

  private static final double IRX_TENOR = 91.0 / 365.0;

  private static final List<RatePoint> POINTS =
      List.of(
          new RatePoint(D14, RateSeries.IRX, 0.0430),
          new RatePoint(D14, RateSeries.FVX, 0.0460),
          new RatePoint(D15, RateSeries.IRX, 0.0435),
          new RatePoint(D15, RateSeries.FVX, 0.0462));

  private static RateCurve curve(double irx, double fvx) {
    return RateCurve.of(List.of(new RateCurve.Node(IRX_TENOR, irx), new RateCurve.Node(5.0, fvx)));
  }

  private static final RateCurve CURVE_14 = curve(0.0430, 0.0460);
  private static final RateCurve CURVE_15 = curve(0.0435, 0.0462);

  private static RateCurveHistory history() {
    return new RateCurveHistory(POINTS, FALLBACK);
  }

  @Test
  void uses_the_points_of_the_session() {
    assertThat(history().at(D15)).isEqualTo(CURVE_15);
  }

  @Test
  void uses_the_last_points_before_the_session() {
    assertThat(history().at(D16)).isEqualTo(CURVE_15);
    assertThat(history().at(LocalDate.of(2027, 3, 1))).isEqualTo(CURVE_15);
  }

  @Test
  void earlier_session_uses_earlier_points() {
    assertThat(history().at(D14)).isEqualTo(CURVE_14);
  }

  @Test
  void falls_back_to_the_configured_rate_before_the_first_point() {
    assertThat(history().at(D13)).isEqualTo(RateCurve.flat(FALLBACK));
  }

  @Test
  void empty_history_always_falls_back() {
    RateCurveHistory empty = new RateCurveHistory(List.of(), FALLBACK);

    assertThat(empty.at(D15)).isEqualTo(RateCurve.flat(FALLBACK));
    assertThat(empty.at(LocalDate.of(2030, 1, 1))).isEqualTo(RateCurve.flat(FALLBACK));
  }

  @Test
  void series_may_have_different_dates() {
    RateCurveHistory mixed =
        new RateCurveHistory(
            List.of(
                new RatePoint(D15, RateSeries.IRX, 0.0435),
                new RatePoint(D14, RateSeries.FVX, 0.0460)),
            FALLBACK);

    assertThat(mixed.at(D15)).isEqualTo(curve(0.0435, 0.0460));
  }

  @Test
  void one_series_alone_gives_a_flat_curve() {
    RateCurveHistory onlyFvx =
        new RateCurveHistory(List.of(new RatePoint(D14, RateSeries.FVX, 0.0460)), FALLBACK);

    RateCurve result = onlyFvx.at(D15);

    assertThat(result.rate(0.01)).isEqualTo(0.0460);
    assertThat(result.rate(1.0)).isEqualTo(0.0460);
    assertThat(result.rate(30.0)).isEqualTo(0.0460);
  }

  @Test
  void input_order_is_irrelevant() {
    List<RatePoint> shuffled = new ArrayList<>(POINTS);
    Collections.shuffle(shuffled, new Random(7));
    RateCurveHistory reference = history();
    RateCurveHistory other = new RateCurveHistory(shuffled, FALLBACK);

    for (LocalDate session : List.of(D13, D14, D15, D16)) {
      assertThat(other.at(session)).isEqualTo(reference.at(session));
    }
  }

  @Test
  void rejects_duplicated_date_and_series() {
    List<RatePoint> duplicated =
        List.of(
            new RatePoint(D14, RateSeries.IRX, 0.0430), new RatePoint(D14, RateSeries.IRX, 0.0431));

    assertThatThrownBy(() -> new RateCurveHistory(duplicated, FALLBACK))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_non_finite_fallback() {
    for (double bad : new double[] {Double.NaN, Double.POSITIVE_INFINITY}) {
      assertThatThrownBy(() -> new RateCurveHistory(POINTS, bad))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test
  void rejects_nulls() {
    List<RatePoint> withNull = new ArrayList<>(POINTS);
    withNull.add(null);

    assertThatThrownBy(() -> new RateCurveHistory(null, FALLBACK))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new RateCurveHistory(withNull, FALLBACK))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> history().at(null)).isInstanceOf(NullPointerException.class);
  }
}
