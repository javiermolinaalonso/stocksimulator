package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.Candle;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ImpliedVolatilitySurfacesTest {

  private static final double TOLERANCE = 1e-12;
  private static final double PREMIUM = 0.02;
  private static final double THIRTY_DAYS = 30.0 / 365;
  private static final EquitySurfaceProfile PROFILE = EquitySurfaceProfile.standard();

  private static final ImpliedVolatilitySurfaces SURFACES = new ImpliedVolatilitySurfaces(PROFILE);
  private static final OptionExpiryCalendar EXPIRIES =
      new OptionExpiryCalendar(TradingCalendar.weekdays());

  private static List<Candle> gbm(double volatility, int days) {
    var config = TestSimulations.config(1, days, TestSimulations.gbm(0.08, volatility));
    return TestSimulations.engine().simulatePath(config, 0).candles();
  }

  private static double atm(List<Candle> candles, int session, double years) {
    return SURFACES.at(candles, session, List.of()).atmVolatility(years);
  }

  private static LocalDate dateOf(List<Candle> candles, int session) {
    return candles.get(session).date();
  }

  private static double closeOf(List<Candle> candles, int session) {
    return candles.get(session).close();
  }

  @Test
  void surface_combines_the_candle_estimate_and_the_profile() {
    var candles = gbm(0.30, 600);

    for (int session : new int[] {252, 400, 599}) {
      var estimate = CandleVolatility.at(candles, session);
      var expected =
          new ImpliedVolatilitySurface(
              dateOf(candles, session),
              estimate.shortTermVolatility(),
              estimate.longRunVolatility(),
              PROFILE.parametersFor(estimate.semideviationRatio()),
              List.of());

      assertThat(fingerprint(SURFACES.at(candles, session, List.of()), candles, session))
          .containsExactly(fingerprint(expected, candles, session));
    }
  }

  @Test
  void short_atm_is_short_term_volatility_plus_premium() {
    var candles = gbm(0.30, 600);

    for (int session : new int[] {252, 400, 599}) {
      double shortTerm = CandleVolatility.at(candles, session).shortTermVolatility();

      assertThat(atm(candles, session, 0)).isCloseTo(shortTerm + PREMIUM, within(TOLERANCE));
    }
  }

  @Test
  void long_end_reverts_to_long_run_plus_premium() {
    var candles = gbm(0.30, 600);

    for (int session : new int[] {252, 400, 599}) {
      double longRun = CandleVolatility.at(candles, session).longRunVolatility();

      assertThat(atm(candles, session, 1000)).isCloseTo(longRun + PREMIUM, within(1e-3));
    }
  }

  // v0 = 0,30 exacto y θ = 0,30 ± 1 % en una serie de magnitud constante; la prima suma
  // 0,02 / 0,30 = 6,7 %, así que el total queda por debajo del 8 % y dentro del 15 %.
  @ParameterizedTest
  @ValueSource(doubles = {0, 1.0 / 365, 30.0 / 365, 0.25, 1, 2})
  void recovers_a_constant_volatility_of_thirty_percent(double years) {
    var candles = TestOptionSeries.constantMagnitude(0.30, 300, 42);

    for (int session : new int[] {252, 300}) {
      assertThat(atm(candles, session, years)).isCloseTo(0.30, within(0.15 * 0.30));
    }
  }

  // Sesgo +6,7 % (prima) - 1 % (Jensen de la raíz) y error típico de la media de 2,6 %: el techo de
  // 6,7 + 3 * 2,6 = 14,5 % cabe en el 15 % con la semilla fija.
  @Test
  void recovers_on_average_a_gbm_of_thirty_percent() {
    var candles = gbm(0.30, 1000);

    for (double years : new double[] {THIRTY_DAYS, 1}) {
      double sum = 0;
      for (int session = 252; session < 1000; session++) {
        sum += atm(candles, session, years);
      }

      assertThat(sum / (1000 - 252)).isCloseTo(0.30, within(0.15 * 0.30));
    }
  }

  @Test
  void recent_turbulence_inverts_the_term_structure() {
    var calm = TestOptionSeries.regimeShift(0.15, 280, 0.60, 20);
    var last = calm.size() - 1;
    assertThat(atm(calm, last, 7.0 / 365)).isGreaterThan(atm(calm, last, 1));

    var settled = TestOptionSeries.regimeShift(0.60, 280, 0.15, 20);
    assertThat(atm(settled, last, 7.0 / 365)).isLessThan(atm(settled, last, 1));
  }

  @Test
  void heavier_falls_lift_puts_above_calls() {
    var candles = TestOptionSeries.asymmetric(0.010, 0.0115, 300);
    int last = candles.size() - 1;
    var surface = SURFACES.at(candles, last, List.of());
    double spot = closeOf(candles, last);
    LocalDate expiry = firstMonthly(dateOf(candles, last));

    double put = surface.volatility(spot, spot * Math.exp(-0.1), expiry, 0);
    double call = surface.volatility(spot, spot * Math.exp(0.1), expiry, 0);

    assertThat(put).isGreaterThan(call);
  }

  @Test
  void symmetric_series_has_a_flat_smile() {
    var candles = TestOptionSeries.asymmetric(0.01, 0.01, 300);
    int last = candles.size() - 1;
    var surface = SURFACES.at(candles, last, List.of());
    double spot = closeOf(candles, last);
    LocalDate expiry = firstMonthly(dateOf(candles, last));

    double put = surface.volatility(spot, spot * Math.exp(-0.1), expiry, 0);
    double call = surface.volatility(spot, spot * Math.exp(0.1), expiry, 0);

    assertThat(put).isCloseTo(call, within(TOLERANCE));
  }

  @Test
  void skew_is_capped_at_the_profile_maximum() {
    var candles = TestOptionSeries.asymmetric(0.005, 0.05, 300);
    int last = candles.size() - 1;
    var estimate = CandleVolatility.at(candles, last);
    var capped =
        new ImpliedVolatilitySurface(
            dateOf(candles, last),
            estimate.shortTermVolatility(),
            estimate.longRunVolatility(),
            new VolatilitySurfaceParameters(PREMIUM, 0.30, 5.0),
            List.of());

    assertThat(fingerprint(SURFACES.at(candles, last, List.of()), candles, last))
        .containsExactly(fingerprint(capped, candles, last));
  }

  @Test
  void atm_rises_after_a_large_drop() {
    var calm = TestOptionSeries.constantMagnitude(0.20, 300, 42);
    var candles = new ArrayList<>(calm);
    Candle previous = calm.get(calm.size() - 1);
    double close = previous.close() * Math.exp(-0.08);
    candles.add(
        new Candle(
            TradingCalendar.weekdays().nextTradingDay(previous.date()),
            previous.close(),
            previous.close(),
            close,
            close,
            previous.volume()));
    int drop = candles.size() - 1;

    assertThat(atm(candles, drop, THIRTY_DAYS)).isGreaterThan(atm(candles, drop - 1, THIRTY_DAYS));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void ignores_candles_after_the_session(boolean truncate) {
    var candles = gbm(0.30, 600);
    int session = 400;
    var other = TestOptionSeries.withDifferentFuture(candles, session, truncate);

    assertThat(fingerprint(SURFACES.at(other, session, List.of()), other, session))
        .containsExactly(fingerprint(SURFACES.at(candles, session, List.of()), candles, session));
  }

  @Test
  void uses_the_session_date_of_the_candles() {
    var candles = gbm(0.30, 300);
    var surface = SURFACES.at(candles, 260, List.of());
    double spot = closeOf(candles, 260);
    LocalDate date = dateOf(candles, 260);

    assertThat(surface.volatility(spot, spot, date, 0)).isPositive();
    assertThatThrownBy(() -> surface.volatility(spot, spot, date.minusDays(1), 0))
        .isInstanceOf(InvalidOptionParametersException.class);
  }

  @Test
  void passes_scheduled_events_through() {
    var candles = gbm(0.30, 300);
    LocalDate date = dateOf(candles, 260);
    LocalDate eventDate = date.plusDays(10);
    LocalDate expiry =
        EXPIRIES.expiries(date).stream()
            .filter(e -> !e.isBefore(eventDate))
            .findFirst()
            .orElseThrow();
    double spot = closeOf(candles, 260);

    var withEvent = SURFACES.at(candles, 260, List.of(new ScheduledEventMove(eventDate, 0.05)));
    var without = SURFACES.at(candles, 260, List.of());

    assertThat(withEvent.volatility(spot, spot, expiry, 0))
        .isGreaterThan(without.volatility(spot, spot, expiry, 0));
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 0, 251, 300})
  void rejects_a_session_without_enough_history(int session) {
    var candles = gbm(0.30, 300);

    assertThatThrownBy(() -> SURFACES.at(candles, session, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void exposes_the_profile_dividend_yield() {
    var surfaces =
        new ImpliedVolatilitySurfaces(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.013));

    assertThat(surfaces.dividendYield()).isEqualTo(0.013);
  }

  @Test
  void rejects_null_arguments() {
    var candles = gbm(0.30, 300);

    assertThatThrownBy(() -> SURFACES.at(null, 260, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> SURFACES.at(candles, 260, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new ImpliedVolatilitySurfaces((EquitySurfaceProfile) null))
        .isInstanceOf(NullPointerException.class);
  }

  private static LocalDate firstMonthly(LocalDate session) {
    return EXPIRIES.expiries(session).stream()
        .filter(expiry -> ExpiryTenor.of(session, expiry) == ExpiryTenor.MONTHLY)
        .findFirst()
        .orElseThrow();
  }

  private static long[] fingerprint(
      ImpliedVolatilitySurface surface, List<Candle> candles, int session) {
    LocalDate date = dateOf(candles, session);
    double spot = closeOf(candles, session);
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
