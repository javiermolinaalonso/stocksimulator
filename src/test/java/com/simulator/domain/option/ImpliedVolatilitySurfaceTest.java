package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.TradingCalendar;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImpliedVolatilitySurfaceTest {

  private static final LocalDate SESSION = LocalDate.of(2026, 3, 16);
  private static final double TOLERANCE = 1e-12;
  private static final double[] HORIZONS = {0, 1.0 / 365, 30.0 / 365, 0.25, 0.5, 1, 2, 5, 30, 100};

  private static VolatilitySurfaceParameters base() {
    return new VolatilitySurfaceParameters(0.02, 0.15, 5);
  }

  private static ImpliedVolatilitySurface surface(double conditional) {
    return new ImpliedVolatilitySurface(SESSION, conditional, 0.25, base());
  }

  private static ImpliedVolatilitySurface surface(
      double conditional, double premium, double speed) {
    return new ImpliedVolatilitySurface(
        SESSION, conditional, 0.25, new VolatilitySurfaceParameters(premium, 0.15, speed));
  }

  static Stream<Arguments> referenceValues() {
    return Stream.of(
        Arguments.of(0, 0.42, 0.12),
        Arguments.of(1.0 / 365, 0.41915906508167783, 0.1216505715918057),
        Arguments.of(30.0 / 365, 0.39720256698643647, 0.15789258458397962),
        Arguments.of(0.25, 0.36328694281514756, 0.19876726212597712),
        Arguments.of(0.5, 0.3330190400817506, 0.22676152444318953),
        Arguments.of(1, 0.3057131408643059, 0.24754561999738414),
        Arguments.of(2, 0.2885299466445848, 0.25894066036370017),
        Arguments.of(5, 0.2775608041491855, 0.26563132345420504));
  }

  @ParameterizedTest
  @MethodSource("referenceValues")
  void atm_volatility_matches_reference_values(double years, double high, double low) {
    assertThat(surface(0.40).atmVolatility(years)).isCloseTo(high, within(TOLERANCE));
    assertThat(surface(0.10).atmVolatility(years)).isCloseTo(low, within(TOLERANCE));
  }

  static Stream<Arguments> conditionalAndPremium() {
    return Stream.of(0.0, 0.10, 0.40, 1.2)
        .flatMap(c -> Stream.of(0.0, 0.02, 0.05).map(p -> Arguments.of(c, p)));
  }

  @ParameterizedTest
  @MethodSource("conditionalAndPremium")
  void short_atm_starts_at_conditional_volatility_plus_premium(double conditional, double premium) {
    double expected = Math.max(conditional + premium, ImpliedVolatilitySurface.MIN_VOLATILITY);

    assertThat(surface(conditional, premium, 5).atmVolatility(0))
        .isCloseTo(expected, within(TOLERANCE));
  }

  @Test
  void is_continuous_at_zero() {
    var surface = surface(0.40);

    assertThat(Math.abs(surface.atmVolatility(1e-12) - surface.atmVolatility(0))).isLessThan(1e-9);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 0.02, 0.05})
  void premium_shifts_the_whole_term_structure(double premium) {
    var surface = surface(0.25, premium, 5);

    for (double years : new double[] {0, 1.0 / 365, 0.7, 2, 30}) {
      assertThat(surface.atmVolatility(years)).isCloseTo(0.25 + premium, within(TOLERANCE));
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.10, 0.40})
  void atm_volatility_reverts_to_long_run_plus_premium(double conditional) {
    var surface = surface(conditional);

    double previous = Double.POSITIVE_INFINITY;
    for (double years : HORIZONS) {
      double distance = Math.abs(surface.atmVolatility(years) - 0.27);
      assertThat(distance).isLessThan(previous);
      previous = distance;
    }
    assertThat(Math.abs(surface.atmVolatility(100) - 0.27)).isLessThan(1e-3);
  }

  @Test
  void atm_volatility_decreases_above_long_run_and_increases_below() {
    var high = surface(0.40);
    var low = surface(0.10);

    for (int i = 1; i < HORIZONS.length; i++) {
      assertThat(high.atmVolatility(HORIZONS[i])).isLessThan(high.atmVolatility(HORIZONS[i - 1]));
      assertThat(low.atmVolatility(HORIZONS[i])).isGreaterThan(low.atmVolatility(HORIZONS[i - 1]));
    }
  }

  @Test
  void flat_when_conditional_equals_long_run() {
    var surface = surface(0.25);

    for (double years : HORIZONS) {
      assertThat(surface.atmVolatility(years)).isCloseTo(0.27, within(TOLERANCE));
    }
  }

  @Test
  void faster_reversion_gets_closer_to_long_run() {
    var slow = surface(0.40, 0.02, 1);
    var fast = surface(0.40, 0.02, 8);

    assertThat(Math.abs(fast.atmVolatility(0.5) - 0.27))
        .isLessThan(Math.abs(slow.atmVolatility(0.5) - 0.27));
  }

  static Stream<Arguments> varianceCombinations() {
    return Stream.of(
        Arguments.of(0.40, 0.25, 0.02, 5.0),
        Arguments.of(0.10, 0.25, 0.02, 5.0),
        Arguments.of(0.25, 0.25, 0.0, 1.0),
        Arguments.of(0.0, 0.0, 0.0, 5.0),
        Arguments.of(5.0, 0.25, 0.02, 50.0),
        Arguments.of(0.01, 2.5, 0.05, 0.5));
  }

  @ParameterizedTest
  @MethodSource("varianceCombinations")
  void atm_total_variance_never_decreases(
      double conditional, double longRun, double premium, double speed) {
    var surface =
        new ImpliedVolatilitySurface(
            SESSION, conditional, longRun, new VolatilitySurfaceParameters(premium, 0.15, speed));

    double previous = 0;
    for (int i = 0; i <= 730; i++) {
      double years = i / 365.0;
      double sigma = surface.atmVolatility(years);
      double total = years * sigma * sigma;
      assertThat(sigma)
          .isBetween(
              ImpliedVolatilitySurface.MIN_VOLATILITY, ImpliedVolatilitySurface.MAX_VOLATILITY);
      assertThat(total).isGreaterThanOrEqualTo(previous * (1 - 1e-12));
      previous = total;
    }
  }

  @Test
  void clamps_to_bounds() {
    var floor =
        new ImpliedVolatilitySurface(SESSION, 0, 0, new VolatilitySurfaceParameters(0, 0.15, 5));

    for (double years : HORIZONS) {
      assertThat(floor.atmVolatility(years)).isEqualTo(0.05);
    }
    assertThat(surface(5.0).atmVolatility(0)).isEqualTo(3.0);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_years(double years) {
    var surface = surface(0.40);

    assertThatThrownBy(() -> surface.atmVolatility(years))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining("plazo");
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_conditional_volatility(double conditional) {
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, conditional, 0.25, base()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_long_run_volatility(double longRun) {
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, 0.4, longRun, base()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_session_and_parameters() {
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(null, 0.4, 0.25, base()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, 0.4, 0.25, null))
        .isInstanceOf(NullPointerException.class);
  }

  private static final LocalDate EXPIRY = LocalDate.of(2026, 4, 17);
  private static final double[] FRACTIONS = {0, 0.5, 1};
  private static final OptionExpiryCalendar CALENDAR =
      new OptionExpiryCalendar(TradingCalendar.weekdays());
  private static final List<ScheduledEventMove> APRIL_EVENT =
      List.of(new ScheduledEventMove(LocalDate.of(2026, 4, 10), 0.05));

  private static ImpliedVolatilitySurface withEvents(List<ScheduledEventMove> events) {
    return new ImpliedVolatilitySurface(SESSION, 0.40, 0.25, base(), events);
  }

  private static long bits(double value) {
    return Double.doubleToLongBits(value);
  }

  private static double totalVariance(double sigma, LocalDate expiry, double fraction) {
    return TimeToExpiry.years(SESSION, expiry, fraction) * sigma * sigma;
  }

  static Stream<Arguments> referenceSmiles() {
    List<ScheduledEventMove> none = List.of();
    return Stream.of(
        Arguments.of(none, EXPIRY, 0.0, 70.0, 0.5734423274950488),
        Arguments.of(none, EXPIRY, 0.0, 90.0, 0.44830920446218014),
        Arguments.of(none, EXPIRY, 0.0, 100.0, 0.3958486654521366),
        Arguments.of(none, EXPIRY, 0.0, 110.0, 0.3483923353985009),
        Arguments.of(none, EXPIRY, 0.0, 130.0, 0.3166789323617093),
        Arguments.of(APRIL_EVENT, EXPIRY, 0.0, 70.0, 0.597789032989849),
        Arguments.of(APRIL_EVENT, EXPIRY, 0.0, 90.0, 0.47905820920375936),
        Arguments.of(APRIL_EVENT, EXPIRY, 0.0, 100.0, 0.4303623948955549),
        Arguments.of(APRIL_EVENT, EXPIRY, 0.0, 110.0, 0.3871599725751896),
        Arguments.of(APRIL_EVENT, EXPIRY, 0.0, 130.0, 0.3588888006078652),
        Arguments.of(none, SESSION, 0.0, 95.0, 0.5669935519962122),
        Arguments.of(none, SESSION, 0.0, 100.0, 0.42),
        Arguments.of(none, SESSION, 0.0, 105.0, 0.336),
        Arguments.of(none, SESSION, 0.5, 95.0, 0.539518231322),
        Arguments.of(none, SESSION, 0.5, 100.0, 0.4195787837971124),
        Arguments.of(none, SESSION, 0.5, 105.0, 0.3356630270376899));
  }

  @ParameterizedTest
  @MethodSource("referenceSmiles")
  void volatility_matches_reference_values(
      List<ScheduledEventMove> events,
      LocalDate expiry,
      double fraction,
      double strike,
      double expected) {
    assertThat(withEvents(events).volatility(100, strike, expiry, fraction))
        .isCloseTo(expected, within(TOLERANCE));
  }

  @Test
  void atm_strike_matches_atm_term_structure() {
    var surface = withEvents(List.of());

    for (LocalDate expiry : CALENDAR.expiries(SESSION)) {
      for (double fraction : FRACTIONS) {
        double years = TimeToExpiry.years(SESSION, expiry, fraction);
        assertThat(surface.volatility(100, 100, expiry, fraction))
            .isCloseTo(surface.atmVolatility(years), within(1e-15));
      }
    }
  }

  @Test
  void otm_puts_above_atm_and_otm_calls_not_above() {
    var surface = withEvents(List.of());

    for (LocalDate expiry : CALENDAR.expiries(SESSION)) {
      for (double fraction : FRACTIONS) {
        double atm = surface.volatility(100, 100, expiry, fraction);
        for (double strike : OptionStrikeGrid.strikes(100, SESSION, expiry)) {
          double sigma = surface.volatility(100, strike, expiry, fraction);
          if (strike < 100) {
            assertThat(sigma).isGreaterThan(atm);
          } else if (strike > 100) {
            assertThat(sigma).isLessThanOrEqualTo(atm);
          }
        }
      }
    }
  }

  @Test
  void flat_smile_without_skew() {
    var flat =
        new ImpliedVolatilitySurface(
            SESSION, 0.40, 0.25, new VolatilitySurfaceParameters(0.02, 0, 5), List.of());

    for (LocalDate expiry : CALENDAR.expiries(SESSION)) {
      double atm = flat.volatility(100, 100, expiry, 0);
      for (double strike : OptionStrikeGrid.strikes(100, SESSION, expiry)) {
        assertThat(flat.volatility(100, strike, expiry, 0)).isEqualTo(atm);
      }
    }
  }

  @Test
  void put_skew_is_steeper_at_short_maturities() {
    var surface = withEvents(List.of());
    LocalDate far = LocalDate.of(2027, 3, 19);

    double shortRatio =
        surface.volatility(100, 90, EXPIRY, 0) / surface.volatility(100, 100, EXPIRY, 0);
    double longRatio = surface.volatility(100, 90, far, 0) / surface.volatility(100, 100, far, 0);

    assertThat(shortRatio).isGreaterThan(longRatio);
  }

  @ParameterizedTest
  @ValueSource(doubles = {105, 130})
  void call_wing_stops_at_the_floor(double strike) {
    var surface = withEvents(List.of());
    double atm = surface.volatility(100, 100, SESSION, 0);

    assertThat(surface.volatility(100, strike, SESSION, 0) / atm).isCloseTo(0.8, within(TOLERANCE));
  }

  @Test
  void event_raises_iv_of_expiries_that_include_it() {
    var plain = withEvents(List.of());
    var withEvent = withEvents(APRIL_EVENT);

    for (double strike : OptionStrikeGrid.strikes(100, SESSION, EXPIRY)) {
      assertThat(withEvent.volatility(100, strike, EXPIRY, 0))
          .isGreaterThan(plain.volatility(100, strike, EXPIRY, 0));
    }
    for (LocalDate early : List.of(SESSION, LocalDate.of(2026, 3, 20))) {
      for (double strike : OptionStrikeGrid.strikes(100, SESSION, early)) {
        assertThat(bits(withEvent.volatility(100, strike, early, 0)))
            .isEqualTo(bits(plain.volatility(100, strike, early, 0)));
      }
    }
  }

  @Test
  void event_on_expiry_day_counts() {
    var withEvent = withEvents(List.of(new ScheduledEventMove(EXPIRY, 0.05)));

    assertThat(withEvent.volatility(100, 100, EXPIRY, 0))
        .isGreaterThan(withEvents(List.of()).volatility(100, 100, EXPIRY, 0));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 3})
  void event_on_or_before_session_does_not_count(int daysBefore) {
    var past = withEvents(List.of(new ScheduledEventMove(SESSION.minusDays(daysBefore), 0.05)));
    var plain = withEvents(List.of());

    for (LocalDate expiry : CALENDAR.expiries(SESSION)) {
      for (double strike : OptionStrikeGrid.strikes(100, SESSION, expiry)) {
        assertThat(bits(past.volatility(100, strike, expiry, 0)))
            .isEqualTo(bits(plain.volatility(100, strike, expiry, 0)));
      }
    }
  }

  @Test
  void without_events_nothing_changes() {
    var legacy = new ImpliedVolatilitySurface(SESSION, 0.40, 0.25, base());
    var empty = withEvents(List.of());

    for (LocalDate expiry : CALENDAR.expiries(SESSION)) {
      for (double strike : OptionStrikeGrid.strikes(100, SESSION, expiry)) {
        assertThat(bits(empty.volatility(100, strike, expiry, 0.5)))
            .isEqualTo(bits(legacy.volatility(100, strike, expiry, 0.5)));
      }
    }
  }

  @Test
  void events_add_their_variances() {
    var events =
        List.of(
            new ScheduledEventMove(LocalDate.of(2026, 3, 20), 0.05),
            new ScheduledEventMove(LocalDate.of(2026, 4, 10), 0.03));

    double plain = totalVariance(withEvents(List.of()).volatility(100, 100, EXPIRY, 0), EXPIRY, 0);
    double with = totalVariance(withEvents(events).volatility(100, 100, EXPIRY, 0), EXPIRY, 0);

    assertThat(with - plain).isCloseTo(0.05 * 0.05 + 0.03 * 0.03, within(1e-15));
  }

  static Stream<Arguments> sessionsAndFractions() {
    return Stream.of(
            LocalDate.of(2026, 3, 16), LocalDate.of(2026, 6, 19), LocalDate.of(2026, 12, 31))
        .flatMap(
            session -> Stream.of(0.0, 0.5, 1.0).map(fraction -> Arguments.of(session, fraction)));
  }

  @ParameterizedTest
  @MethodSource("sessionsAndFractions")
  void stays_within_bounds_and_total_variance_never_decreases(LocalDate session, double fraction) {
    double[][] states = {{0, 0}, {0.05, 0.15}, {0.25, 0.25}, {0.8, 0.4}, {5.0, 2.5}};
    double[][] shapes = {{0, 0, 0.5}, {0.02, 0.15, 5}, {0.03, 0.30, 4}, {0.05, 3.0, 50}};
    List<List<ScheduledEventMove>> eventSets =
        List.of(
            List.of(),
            List.of(
                new ScheduledEventMove(session.plusDays(10), 0.1),
                new ScheduledEventMove(session.plusDays(200), 0.5)));
    List<LocalDate> expiries = CALENDAR.expiries(session);

    for (double spot : new double[] {100, 47.6}) {
      TreeSet<Double> strikes = new TreeSet<>(List.of(0.2 * spot, 5 * spot));
      for (LocalDate expiry : expiries) {
        strikes.addAll(OptionStrikeGrid.strikes(spot, session, expiry));
      }
      for (double[] state : states) {
        for (double[] shape : shapes) {
          var parameters = new VolatilitySurfaceParameters(shape[0], shape[1], shape[2]);
          for (var events : eventSets) {
            var surface =
                new ImpliedVolatilitySurface(session, state[0], state[1], parameters, events);
            for (double strike : strikes) {
              double previous = 0;
              for (LocalDate expiry : expiries) {
                double sigma = surface.volatility(spot, strike, expiry, fraction);
                double total = TimeToExpiry.years(session, expiry, fraction) * sigma * sigma;
                assertThat(sigma)
                    .isBetween(
                        ImpliedVolatilitySurface.MIN_VOLATILITY,
                        ImpliedVolatilitySurface.MAX_VOLATILITY);
                assertThat(total).isGreaterThanOrEqualTo(previous * (1 - 1e-12));
                previous = total;
              }
            }
          }
        }
      }
    }
  }

  static Stream<Arguments> invalidPrices() {
    return Stream.of(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        .map(Arguments::of);
  }

  @ParameterizedTest
  @MethodSource("invalidPrices")
  void rejects_invalid_spot(double spot) {
    var surface = withEvents(List.of());

    assertThatThrownBy(() -> surface.volatility(spot, 100, EXPIRY, 0))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining("subyacente");
  }

  @ParameterizedTest
  @MethodSource("invalidPrices")
  void rejects_invalid_strike(double strike) {
    var surface = withEvents(List.of());

    assertThatThrownBy(() -> surface.volatility(100, strike, EXPIRY, 0))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining("strike");
  }

  @Test
  void rejects_expiry_before_session() {
    var surface = withEvents(List.of());

    assertThatThrownBy(() -> surface.volatility(100, 100, SESSION.minusDays(1), 0))
        .isInstanceOf(InvalidOptionParametersException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.1, 1.1, Double.NaN})
  void rejects_invalid_session_fraction(double fraction) {
    var surface = withEvents(List.of());

    assertThatThrownBy(() -> surface.volatility(100, 100, EXPIRY, fraction))
        .isInstanceOf(InvalidOptionParametersException.class);
  }

  @Test
  void rejects_null_expiry_and_events() {
    var surface = withEvents(List.of());

    assertThatThrownBy(() -> surface.volatility(100, 100, null, 0))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new ImpliedVolatilitySurface(SESSION, 0.4, 0.25, base(), null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void same_input_same_output() {
    var first = surface(0.40);
    var second = surface(0.40);

    for (double years : HORIZONS) {
      assertThat(Double.doubleToLongBits(first.atmVolatility(years)))
          .isEqualTo(Double.doubleToLongBits(second.atmVolatility(years)));
    }
  }
}
