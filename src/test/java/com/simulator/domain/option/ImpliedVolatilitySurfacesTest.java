package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchModel;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.PathWithVolatility;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ImpliedVolatilitySurfacesTest {

  private static final double TOLERANCE = 1e-12;
  private static final double SQRT_YEAR =
      Math.sqrt(GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR);
  private static final double THIRTY_DAYS = 30.0 / 365;

  private static final ImpliedVolatilitySurfaces SURFACES =
      new ImpliedVolatilitySurfaces(PriceModels.standard(), VolatilitySurfaceProfiles.standard());
  private static final OptionExpiryCalendar EXPIRIES =
      new OptionExpiryCalendar(TradingCalendar.weekdays());

  private static PriceModelSettings largeCap() {
    return PriceModels.standard().settings("gjr-garch-t", Map.of());
  }

  private static PriceModelSettings globalIndex() {
    return PriceModels.standard()
        .settings("gjr-garch-t", new GjrGarchModel().profileValues(AssetProfiles.GLOBAL_INDEX));
  }

  private static PathWithVolatility trace(SimulationConfig config, int pathIndex) {
    return TestSimulations.engine().tracePath(config, pathIndex);
  }

  private static LocalDate dateOf(PathWithVolatility path, int session) {
    return path.path().candles().get(session).date();
  }

  private static double closeOf(PathWithVolatility path, int session) {
    return path.path().candles().get(session).close();
  }

  private static double atm(
      SimulationConfig config, PathWithVolatility path, int session, double years) {
    return SURFACES.at(config, path, session, List.of()).atmVolatility(years);
  }

  @Test
  void short_atm_is_annualized_conditional_volatility_plus_premium() {
    var config = TestSimulations.config(1, 300, largeCap());
    var path = trace(config, 0);

    for (int session : new int[] {0, 1, 150, 299}) {
      double conditional = path.forecastDailyLogVolatilities().get(session) * SQRT_YEAR;

      assertThat(atm(config, path, session, 0)).isCloseTo(conditional + 0.02, within(TOLERANCE));
    }
  }

  @Test
  void short_atm_uses_the_premium_of_the_asset_profile() {
    var config = TestSimulations.config(1, 300, globalIndex());
    var path = trace(config, 0);

    for (int session : new int[] {0, 1, 150, 299}) {
      double conditional = path.forecastDailyLogVolatilities().get(session) * SQRT_YEAR;

      assertThat(atm(config, path, session, 0)).isCloseTo(conditional + 0.03, within(TOLERANCE));
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 1.0 / 365, 1, 30})
  void gbm_without_profile_is_flat_at_the_long_run_volatility_plus_premium(double years) {
    var config = TestSimulations.config(1, 5, TestSimulations.gbm(0.08, 0.30));
    var path = trace(config, 0);

    assertThat(atm(config, path, 0, years)).isCloseTo(0.32, within(TOLERANCE));
  }

  @Test
  void garch_long_end_reverts_to_the_model_long_run_volatility() {
    var model = TestSimulations.gjr(Map.of("longRunVolatility", "0.40"));
    var config = TestSimulations.config(1, 20, model);
    var path = trace(config, 0);

    assertThat(atm(config, path, 0, 1000)).isCloseTo(0.42, within(1e-3));
  }

  @Test
  void atm_rises_after_a_large_drop() {
    var config = TestSimulations.config(1, 2000, largeCap());
    var path = trace(config, 0);
    var candles = path.path().candles();
    var forecasts = path.forecastDailyLogVolatilities();

    int drops = 0;
    for (int c = 1; c < candles.size(); c++) {
      double logReturn = Math.log(candles.get(c).close() / candles.get(c - 1).close());
      if (logReturn < -3 * forecasts.get(c - 1)) {
        drops++;
        double before = atm(config, path, c - 1, THIRTY_DAYS);

        assertThat(atm(config, path, c, THIRTY_DAYS)).isGreaterThan(before);
        if (c + 1 < candles.size()) {
          assertThat(atm(config, path, c + 1, THIRTY_DAYS)).isGreaterThan(before);
        }
      }
    }
    assertThat(drops).isPositive();
  }

  @Test
  void same_session_same_surface_whatever_was_computed_before() {
    var config = TestSimulations.config(3, 800, largeCap());
    var other = TestSimulations.config(5, 800, largeCap());
    var cold = TestSimulations.engine();
    var warm = TestSimulations.engine();

    long[] expected = fingerprint(config, cold.tracePath(config, 2), 700);

    var warmPath = warm.tracePath(config, 2);
    for (int session = 0; session < 700; session++) {
      atm(config, warmPath, session, THIRTY_DAYS);
    }

    assertThat(fingerprint(config, warmPath, 700)).containsExactly(expected);
    assertThat(fingerprint(other, warm.tracePath(other, 2), 700)).containsExactly(expected);
    assertThat(fingerprint(config, warm.tracePath(config, 1), 700)).isNotEqualTo(expected);
  }

  @Test
  void uses_the_session_date_of_the_path() {
    var config = TestSimulations.config(1, 30, largeCap());
    var path = trace(config, 0);
    var surface = SURFACES.at(config, path, 10, List.of());
    double spot = closeOf(path, 10);
    LocalDate date = dateOf(path, 10);

    assertThat(surface.volatility(spot, spot, date, 0)).isPositive();
    assertThatThrownBy(() -> surface.volatility(spot, spot, date.minusDays(1), 0))
        .isInstanceOf(InvalidOptionParametersException.class);
  }

  @Test
  void passes_scheduled_events_through() {
    var config = TestSimulations.config(1, 30, largeCap());
    var path = trace(config, 0);
    LocalDate date = dateOf(path, 10);
    LocalDate eventDate = date.plusDays(10);
    LocalDate expiry =
        EXPIRIES.expiries(date).stream()
            .filter(e -> !e.isBefore(eventDate))
            .findFirst()
            .orElseThrow();
    double spot = closeOf(path, 10);

    var withEvent = SURFACES.at(config, path, 10, List.of(new ScheduledEventMove(eventDate, 0.05)));
    var without = SURFACES.at(config, path, 10, List.of());

    assertThat(withEvent.volatility(spot, spot, expiry, 0))
        .isGreaterThan(without.volatility(spot, spot, expiry, 0));
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 30})
  void rejects_a_session_outside_the_path(int session) {
    var config = TestSimulations.config(1, 30, largeCap());
    var path = trace(config, 0);

    assertThatThrownBy(() -> SURFACES.at(config, path, session, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_arguments() {
    var config = TestSimulations.config(1, 30, largeCap());
    var path = trace(config, 0);

    assertThatThrownBy(() -> SURFACES.at(null, path, 0, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> SURFACES.at(config, null, 0, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> SURFACES.at(config, path, 0, null))
        .isInstanceOf(NullPointerException.class);
  }

  private static long[] fingerprint(
      SimulationConfig config, PathWithVolatility path, int session) {
    var surface = SURFACES.at(config, path, session, List.of());
    LocalDate date = dateOf(path, session);
    double spot = closeOf(path, session);
    List<Long> bits = new ArrayList<>();
    for (LocalDate expiry : EXPIRIES.expiries(date)) {
      for (double strike : OptionStrikeGrid.strikes(spot, date, expiry)) {
        for (double fraction : new double[] {0, 1}) {
          bits.add(Double.doubleToLongBits(surface.volatility(spot, strike, expiry, fraction)));
        }
      }
    }
    return bits.stream().mapToLong(Long::longValue).toArray();
  }
}
