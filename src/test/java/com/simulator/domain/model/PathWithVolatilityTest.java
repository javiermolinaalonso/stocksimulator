package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.support.TestSimulations;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PathWithVolatilityTest {

  private static final SimulatedPath PATH =
      TestSimulations.engine().simulatePath(TestSimulations.config(1, 3), 0);

  @Test
  void rejects_null_path() {
    List<Double> forecasts = List.of(0.01, 0.01, 0.01);
    assertThatThrownBy(() -> new PathWithVolatility(null, forecasts))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_null_forecasts() {
    assertThatThrownBy(() -> new PathWithVolatility(PATH, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_forecasts_with_a_different_size_than_the_candles() {
    List<Double> forecasts = List.of(0.01, 0.01);
    assertThatThrownBy(() -> new PathWithVolatility(PATH, forecasts))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(
      doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_negative_or_non_finite_forecasts(double invalid) {
    List<Double> forecasts = List.of(0.01, invalid, 0.01);
    assertThatThrownBy(() -> new PathWithVolatility(PATH, forecasts))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void accepts_zero_volatility() {
    PathWithVolatility traced = new PathWithVolatility(PATH, List.of(0.0, 0.0, 0.0));

    assertThat(traced.forecastDailyLogVolatilities()).containsExactly(0.0, 0.0, 0.0);
  }

  @Test
  void copies_the_forecasts_defensively() {
    List<Double> forecasts = new ArrayList<>(List.of(0.01, 0.02, 0.03));
    PathWithVolatility traced = new PathWithVolatility(PATH, forecasts);

    forecasts.set(0, 0.5);

    assertThat(traced.forecastDailyLogVolatilities()).containsExactly(0.01, 0.02, 0.03);
  }

  @Test
  void exposes_unmodifiable_forecasts() {
    PathWithVolatility traced = new PathWithVolatility(PATH, List.of(0.01, 0.02, 0.03));
    List<Double> exposed = traced.forecastDailyLogVolatilities();

    assertThatThrownBy(() -> exposed.set(0, 0.5))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
