package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.rates.RateCurve;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.assertj.core.data.Percentage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class OptionChainsTest {

  private static final double R = BlackScholes.DEFAULT_RISK_FREE_RATE;
  private static final RateCurve FLAT = RateCurve.flat(R);
  private static final double SHORT_RATE = 0.02;
  private static final RateCurve CURVE =
      RateCurve.of(List.of(new RateCurve.Node(0.25, SHORT_RATE), new RateCurve.Node(5.0, 0.06)));
  private static final int DAYS = 600;
  private static final int[] SESSIONS = {252, 300, 450, 599};
  private static final UUID ID = TestSimulations.ID;
  private static final OptionExpiryCalendar CALENDAR =
      new OptionExpiryCalendar(TradingCalendar.weekdays());
  private static final ImpliedVolatilitySurfaces SURFACES =
      new ImpliedVolatilitySurfaces(EquitySurfaceProfile.standard());

  private static final double Q = 0.02;
  private static final EquitySurfaceProfile DIVIDEND_PROFILE =
      new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, Q);
  private static final ImpliedVolatilitySurfaces DIVIDEND_SURFACES =
      new ImpliedVolatilitySurfaces(DIVIDEND_PROFILE);

  private static OptionChains chains() {
    return chains(SURFACES);
  }

  private static OptionChains chains(ImpliedVolatilitySurfaces surfaces) {
    return new OptionChains(
        CALENDAR,
        surfaces,
        OptionSpreadParameters.standard(),
        OptionActivityParameters.standard(),
        SeededRandomProvider::new);
  }

  private static PriceModelSettings garch() {
    return TestSimulations.gjr(Map.of());
  }

  private static List<SimulatedPath> paths() {
    return List.of(enginePath(TestSimulations.gbm(0.08, 0.30), 1), enginePath(garch(), 1));
  }

  private static SimulatedPath enginePath(PriceModelSettings model, int pathIndex) {
    return TestSimulations.engine().simulatePath(TestSimulations.config(2, DAYS, model), pathIndex);
  }

  private static SimulatedPath garchPath() {
    return paths().get(1);
  }

  private static LocalDate dateOf(SimulatedPath path, int session) {
    return path.candles().get(session).date();
  }

  private static double closeOf(SimulatedPath path, int session) {
    return path.candles().get(session).close();
  }

  private static OptionQuote quote(OptionChainStrike strike, OptionType type) {
    return type == OptionType.CALL ? strike.call() : strike.put();
  }

  private static List<OptionChain> allChains() {
    return allChains(SURFACES);
  }

  private static List<OptionChain> allChains(ImpliedVolatilitySurfaces surfaces) {
    return allChains(surfaces, FLAT);
  }

  private static List<OptionChain> allChains(ImpliedVolatilitySurfaces surfaces, RateCurve rates) {
    var chains = chains(surfaces);
    var result = new ArrayList<OptionChain>();
    for (var path : paths()) {
      for (int session : SESSIONS) {
        result.add(chains.at(ID, path, session, rates, List.of()));
      }
    }
    return result;
  }

  @Test
  void lists_the_calendar_expiries_with_the_grid_strikes() {
    var chains = chains();
    for (var path : paths()) {
      for (int session : SESSIONS) {
        var date = dateOf(path, session);
        double spot = closeOf(path, session);

        var chain = chains.at(ID, path, session, FLAT, List.of());

        assertThat(chain.session()).isEqualTo(date);
        assertThat(chain.spot()).isEqualTo(spot);
        assertThat(chain.riskFreeRate()).isEqualTo(R);
        var expected = CALENDAR.expiries(date);
        assertThat(chain.expiries()).extracting(OptionChainExpiry::expiry).isEqualTo(expected);
        assertThat(chain.expiries().get(0).tenor()).isEqualTo(ExpiryTenor.ZERO_DTE);
        for (var expiry : chain.expiries()) {
          assertThat(expiry.strikes())
              .extracting(OptionChainStrike::strike)
              .isEqualTo(OptionStrikeGrid.strikes(spot, date, expiry.expiry()));
          assertThat(expiry.tenor()).isEqualTo(ExpiryTenor.of(date, expiry.expiry()));
          assertThat(expiry.years()).isEqualTo(TimeToExpiry.years(date, expiry.expiry(), 0));
        }
      }
    }
  }

  @Test
  void prices_and_greeks_come_from_black_scholes_and_the_surface() {
    var path = garchPath();
    double spot = closeOf(path, 300);
    var surface = SURFACES.at(path.candles(), 300, List.of());

    var chain = chains().at(ID, path, 300, FLAT, List.of());

    for (var expiry : chain.expiries()) {
      for (var strike : expiry.strikes()) {
        for (var type : OptionType.values()) {
          var quote = quote(strike, type);
          double iv = surface.volatility(spot, strike.strike(), expiry.expiry(), 0);
          var valuation =
              BlackScholes.value(type, spot, strike.strike(), expiry.years(), iv, R, 0.0);

          assertThat(quote.impliedVolatility()).isEqualTo(iv);
          assertThat(quote.valuation()).isEqualTo(valuation);
          assertThat(quote.mid()).isEqualTo(Math.max(0, valuation.price()));
        }
      }
    }
  }

  @Test
  void zero_dte_at_the_close_is_worth_its_intrinsic_value() {
    for (var chain : allChains()) {
      double spot = chain.spot();
      var zeroDte = chain.expiries().get(0);
      for (var strike : zeroDte.strikes()) {
        assertThat(strike.call().mid())
            .isCloseTo(Math.max(spot - strike.strike(), 0), within(1e-9 * spot));
        assertThat(strike.put().mid())
            .isCloseTo(Math.max(strike.strike() - spot, 0), within(1e-9 * spot));
      }
    }
  }

  // Tolerancia 1e-8 * S: el max(0, ...) del mid recorta el negativo ínfimo del ala lejana.
  @Test
  void put_call_parity_holds() {
    for (var chain : allChains()) {
      double spot = chain.spot();
      for (var expiry : chain.expiries()) {
        double discount = Math.exp(-R * expiry.years());
        for (var strike : expiry.strikes()) {
          double parity = spot - strike.strike() * discount;

          assertThat(strike.call().mid() - strike.put().mid())
              .isCloseTo(parity, within(1e-8 * spot));
        }
      }
    }
  }

  @Test
  void put_call_parity_holds_with_dividend() {
    for (var chain : allChains(DIVIDEND_SURFACES)) {
      double spot = chain.spot();
      for (var expiry : chain.expiries()) {
        if (expiry.years() <= 0) {
          continue;
        }
        double forward = spot * Math.exp(-Q * expiry.years());
        double discount = Math.exp(-R * expiry.years());
        for (var strike : expiry.strikes()) {
          assertThat(strike.call().mid() - strike.put().mid())
              .isCloseTo(forward - strike.strike() * discount, within(1e-8 * spot));
        }
      }
    }
  }

  @Test
  void each_expiry_uses_its_own_rate() {
    var chains = chains();
    var flatTwoPercent = chains(SURFACES);
    for (var path : paths()) {
      for (int session : SESSIONS) {
        var chain = chains.at(ID, path, session, CURVE, List.of());
        var expiries = chain.expiries();
        assertThat(expiries.get(0).years()).isLessThan(0.25);
        assertThat(expiries.get(expiries.size() - 1).years()).isGreaterThan(1.0);
        double spot = chain.spot();
        for (var expiry : expiries) {
          double discount = Math.exp(-CURVE.rate(expiry.years()) * expiry.years());
          for (var strike : expiry.strikes()) {
            assertThat(strike.call().mid() - strike.put().mid())
                .isCloseTo(spot - strike.strike() * discount, within(1e-8 * spot));
          }
        }

        var single = flatTwoPercent.at(ID, path, session, RateCurve.flat(SHORT_RATE), List.of());
        var last = expiries.size() - 1;
        var curvePuts = expiries.get(last).strikes();
        var flatPuts = single.expiries().get(last).strikes();
        double maxDifference = 0;
        for (int i = 0; i < curvePuts.size(); i++) {
          maxDifference =
              Math.max(
                  maxDifference,
                  Math.abs(curvePuts.get(i).put().mid() - flatPuts.get(i).put().mid()));
        }
        assertThat(maxDifference).isGreaterThan(1e-6);
      }
    }
  }

  @Test
  void parity_with_rate_curve_and_dividend() {
    for (var chain : allChains(DIVIDEND_SURFACES, CURVE)) {
      double spot = chain.spot();
      for (var expiry : chain.expiries()) {
        double forward = spot * Math.exp(-Q * expiry.years());
        double discount = Math.exp(-CURVE.rate(expiry.years()) * expiry.years());
        for (var strike : expiry.strikes()) {
          assertThat(strike.call().mid() - strike.put().mid())
              .isCloseTo(forward - strike.strike() * discount, within(1e-8 * spot));
        }
      }
    }
  }

  @Test
  void flat_curve_is_identical_to_a_single_rate() {
    var path = garchPath();
    var surface = SURFACES.at(path.candles(), 300, List.of());

    var chain = chains().at(ID, path, 300, RateCurve.flat(R), List.of());

    for (var expiry : chain.expiries()) {
      for (var strike : expiry.strikes()) {
        for (var type : OptionType.values()) {
          double iv = surface.volatility(chain.spot(), strike.strike(), expiry.expiry(), 0);
          var expected =
              BlackScholes.value(type, chain.spot(), strike.strike(), expiry.years(), iv, R, 0.0);

          assertThat(quote(strike, type).valuation()).isEqualTo(expected);
        }
      }
    }
  }

  @Test
  void chain_reports_the_short_end_rate() {
    var chain = chains().at(ID, garchPath(), 300, CURVE, List.of());

    assertThat(chain.riskFreeRate()).isEqualTo(CURVE.rate(0));
    assertThat(chain.riskFreeRate()).isEqualTo(SHORT_RATE);
  }

  static Stream<Arguments> dividendsAndRates() {
    return Stream.of(0.0, Q)
        .flatMap(q -> Stream.of(FLAT, CURVE).map(rates -> Arguments.of(q, rates)));
  }

  @ParameterizedTest
  @MethodSource("dividendsAndRates")
  void quotes_are_consistent(double dividend, RateCurve rates) {
    for (var chain : allChains(surfacesWith(dividend), rates)) {
      for (var expiry : chain.expiries()) {
        for (var strike : expiry.strikes()) {
          for (var type : OptionType.values()) {
            var quote = quote(strike, type);
            assertThat(quote.bid()).isGreaterThanOrEqualTo(0).isLessThanOrEqualTo(quote.mid());
            assertThat(quote.ask()).isGreaterThanOrEqualTo(quote.mid());
            assertThat(Double.isFinite(quote.bid())).isTrue();
            assertThat(Double.isFinite(quote.mid())).isTrue();
            assertThat(Double.isFinite(quote.ask())).isTrue();
          }
        }
      }
    }
  }

  private static ImpliedVolatilitySurfaces surfacesWith(double dividend) {
    return new ImpliedVolatilitySurfaces(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, dividend));
  }

  @ParameterizedTest
  @MethodSource("dividendsAndRates")
  void implied_volatility_stays_within_bounds(double dividend, RateCurve rates) {
    var surfaces = surfacesWith(dividend);
    var chains = chains(surfaces);
    var flat = TestOptionSeries.fromLogReturns(new double[300]);
    var extreme = TestOptionSeries.constantMagnitude(8.0, 300, 42);
    var all = new ArrayList<>(allChains(surfaces, rates));
    var flatChains = new ArrayList<OptionChain>();
    var extremeChains = new ArrayList<OptionChain>();
    for (int session : new int[] {252, 300}) {
      flatChains.add(chains.at(ID, new SimulatedPath(0, flat), session, rates, List.of()));
      extremeChains.add(chains.at(ID, new SimulatedPath(0, extreme), session, rates, List.of()));
    }
    all.addAll(flatChains);
    all.addAll(extremeChains);

    for (var chain : all) {
      for (var ivs : impliedVolatilities(chain)) {
        assertThat(ivs)
            .isBetween(
                ImpliedVolatilitySurface.MIN_VOLATILITY, ImpliedVolatilitySurface.MAX_VOLATILITY);
      }
    }
    for (var chain : flatChains) {
      assertThat(impliedVolatilities(chain)).allMatch(iv -> iv == 0.05);
    }
    for (var chain : extremeChains) {
      assertThat(impliedVolatilities(chain).stream().mapToDouble(Double::doubleValue).max())
          .hasValue(3.0);
    }
  }

  private static List<Double> impliedVolatilities(OptionChain chain) {
    return chain.expiries().stream()
        .flatMap(expiry -> expiry.strikes().stream())
        .flatMap(strike -> Stream.of(strike.call(), strike.put()))
        .map(OptionQuote::impliedVolatility)
        .toList();
  }

  @Test
  void relative_spread_grows_out_of_the_money() {
    for (var chain : allChains()) {
      double spot = chain.spot();
      for (var expiry : chain.expiries()) {
        var calls =
            expiry.strikes().stream()
                .filter(s -> s.strike() > spot)
                .sorted(Comparator.comparingDouble(OptionChainStrike::strike))
                .map(OptionChainStrike::call)
                .toList();
        var puts =
            expiry.strikes().stream()
                .filter(s -> s.strike() < spot)
                .sorted(Comparator.comparingDouble(OptionChainStrike::strike).reversed())
                .map(OptionChainStrike::put)
                .toList();
        for (var side : List.of(calls, puts)) {
          var relative =
              side.stream()
                  .filter(q -> q.mid() >= 1e-8 * spot)
                  .map(q -> (q.ask() - q.bid()) / q.mid())
                  .toList();
          for (int i = 1; i < relative.size(); i++) {
            assertThat(relative.get(i)).isGreaterThan(relative.get(i - 1));
          }
        }
      }
    }
  }

  @Test
  void activity_decreases_away_from_the_money() {
    boolean strictSomewhere = false;
    for (var chain : allChains()) {
      double logSpot = Math.log(chain.spot());
      for (var expiry : chain.expiries()) {
        var byDistance =
            expiry.strikes().stream()
                .sorted(Comparator.comparingDouble(s -> Math.abs(Math.log(s.strike()) - logSpot)))
                .toList();
        for (var type : OptionType.values()) {
          var quotes = byDistance.stream().map(s -> quote(s, type)).toList();
          for (int i = 0; i < quotes.size(); i++) {
            assertThat(quotes.get(i).volume()).isGreaterThanOrEqualTo(0);
            assertThat(quotes.get(i).openInterest()).isGreaterThanOrEqualTo(0);
            if (i > 0) {
              assertThat(quotes.get(i).volume()).isLessThanOrEqualTo(quotes.get(i - 1).volume());
              assertThat(quotes.get(i).openInterest())
                  .isLessThanOrEqualTo(quotes.get(i - 1).openInterest());
            }
          }
          if (quotes.get(0).volume() > quotes.get(quotes.size() - 1).volume()) {
            strictSomewhere = true;
          }
        }
      }
    }
    assertThat(strictSomewhere).isTrue();
  }

  @ParameterizedTest
  @MethodSource("dividendsAndRates")
  void same_inputs_same_chain(double dividend, RateCurve rates) {
    var surfaces = surfacesWith(dividend);
    var path = garchPath();
    var fresh = chains(surfaces).at(ID, path, 450, rates, List.of());

    var otherChains = chains(surfaces);
    for (int session = 252; session < 450; session += 10) {
      otherChains.at(ID, enginePath(garch(), 1), session, rates, List.of());
    }
    var warmed = otherChains.at(ID, enginePath(garch(), 1), 450, rates, List.of());

    assertThat(warmed).isEqualTo(fresh);
    assertThat(chains(surfaces).at(ID, path, 450, rates, List.of())).isEqualTo(fresh);
  }

  @Test
  void same_candles_same_valuation_whatever_the_asset() {
    var path = garchPath();
    var otherId = new UUID(5, 9);
    var otherPath = new SimulatedPath(3, path.candles());
    var reference = chains().at(ID, path, 450, FLAT, List.of());

    var otherAsset = chains().at(otherId, path, 450, FLAT, List.of());
    var otherIndex = chains().at(ID, otherPath, 450, FLAT, List.of());

    assertThat(TestOptionSeries.valuationOnly(otherAsset))
        .isEqualTo(TestOptionSeries.valuationOnly(reference));
    assertThat(TestOptionSeries.valuationOnly(otherIndex))
        .isEqualTo(TestOptionSeries.valuationOnly(reference));
    assertThat(otherAsset).isNotEqualTo(reference);
    assertThat(otherIndex).isNotEqualTo(reference);
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void ignores_candles_after_the_session(boolean truncate) {
    var path = garchPath();
    var other =
        new SimulatedPath(
            path.index(), TestOptionSeries.withDifferentFuture(path.candles(), 300, truncate));

    assertThat(chains().at(ID, other, 300, FLAT, List.of()))
        .isEqualTo(chains().at(ID, path, 300, FLAT, List.of()));
  }

  @Test
  void filters_one_expiry() {
    var path = garchPath();
    var full = chains().at(ID, path, 300, FLAT, List.of());

    for (var expiry : full.expiries()) {
      var filtered = chains().at(ID, path, 300, FLAT, expiry.expiry(), List.of());

      assertThat(filtered.expiries()).containsExactly(expiry);
      assertThat(filtered.session()).isEqualTo(full.session());
      assertThat(filtered.spot()).isEqualTo(full.spot());
    }
  }

  static Stream<Arguments> unlistedExpiries() {
    return Stream.of(
        Arguments.of(
            "next natural day", (UnaryOperator<LocalDate>) OptionChainsTest::firstUnlistedDay),
        Arguments.of(
            "next saturday",
            (UnaryOperator<LocalDate>) d -> d.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))),
        Arguments.of("day before the session", (UnaryOperator<LocalDate>) d -> d.minusDays(1)),
        Arguments.of("three years later", (UnaryOperator<LocalDate>) d -> d.plusYears(3)));
  }

  private static LocalDate firstUnlistedDay(LocalDate session) {
    var listed = CALENDAR.expiries(session);
    var day = session.plusDays(1);
    while (listed.contains(day)) {
      day = day.plusDays(1);
    }
    return day;
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unlistedExpiries")
  void rejects_an_expiry_that_is_not_listed(String name, UnaryOperator<LocalDate> request) {
    var path = garchPath();
    var requested = request.apply(dateOf(path, 300));
    var chains = chains();

    assertThatThrownBy(() -> chains.at(ID, path, 300, FLAT, requested, List.of()))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining(requested.toString())
        .hasMessageContaining("vencimiento");
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 251, DAYS})
  void rejects_a_session_out_of_range(int session) {
    var path = garchPath();
    var chains = chains();

    assertThatThrownBy(() -> chains.at(ID, path, session, FLAT, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_nulls() {
    var path = garchPath();
    var chains = chains();
    var expiry = dateOf(path, 300);

    assertThatThrownBy(() -> chains.at(null, path, 300, FLAT, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, null, 300, FLAT, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, path, 300, FLAT, null, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(null, path, 300, FLAT, expiry, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, null, 300, FLAT, expiry, List.of()))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void constructor_rejects_nulls() {
    var spread = OptionSpreadParameters.standard();
    var activity = OptionActivityParameters.standard();

    assertThatThrownBy(
            () -> new OptionChains(null, SURFACES, spread, activity, SeededRandomProvider::new))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> new OptionChains(CALENDAR, null, spread, activity, SeededRandomProvider::new))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> new OptionChains(CALENDAR, SURFACES, null, activity, SeededRandomProvider::new))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> new OptionChains(CALENDAR, SURFACES, spread, null, SeededRandomProvider::new))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new OptionChains(CALENDAR, SURFACES, spread, activity, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_null_rates() {
    var path = garchPath();
    var chains = chains();
    var expiry = dateOf(path, 300);

    assertThatThrownBy(() -> chains.at(ID, path, 300, (RateCurve) null, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, path, 300, null, expiry, List.of()))
        .isInstanceOf(NullPointerException.class);
  }

  private static final double EVENT_MOVE = 0.05;
  // Identidad algebraica de la superficie: solo queda el error de redondeo de dobles.
  private static final Percentage VARIANCE_TOLERANCE = Percentage.withPercentage(1e-7);

  private static OptionChain chainWith(List<ScheduledEventMove> events) {
    return chains().at(ID, garchPath(), 300, FLAT, events);
  }

  private static List<ScheduledEventMove> eventsAt(LocalDate date, double... moves) {
    return Arrays.stream(moves).mapToObj(move -> new ScheduledEventMove(date, move)).toList();
  }

  private static LocalDate expiryDate(OptionChain chain, int index) {
    return chain.expiries().get(index).expiry();
  }

  private static boolean unbounded(double volatility) {
    return volatility > ImpliedVolatilitySurface.MIN_VOLATILITY
        && volatility < ImpliedVolatilitySurface.MAX_VOLATILITY;
  }

  private static double atmVolatility(OptionChain chain, int expiryIndex) {
    return chain.expiries().get(expiryIndex).strikes().stream()
        .min(Comparator.comparingDouble(strike -> Math.abs(strike.strike() - chain.spot())))
        .orElseThrow()
        .call()
        .impliedVolatility();
  }

  private static void assertAddedVariance(
      OptionChain without, OptionChain with, int firstAffected, double addedVariance) {
    for (int i = firstAffected; i < without.expiries().size(); i++) {
      var plain = without.expiries().get(i);
      var shocked = with.expiries().get(i);
      for (int s = 0; s < plain.strikes().size(); s++) {
        double sigma0 = plain.strikes().get(s).call().impliedVolatility();
        double sigmaE = shocked.strikes().get(s).call().impliedVolatility();
        if (unbounded(sigma0) && unbounded(sigmaE)) {
          double delta = sigmaE * sigmaE * plain.years() - sigma0 * sigma0 * plain.years();
          assertThat(delta).isCloseTo(addedVariance, VARIANCE_TOLERANCE);
        }
      }
      assertThat(atmVolatility(with, i)).isGreaterThan(atmVolatility(without, i));
    }
  }

  @Test
  void event_variance_enters_only_expiries_on_or_after_the_event() {
    var without = chainWith(List.of());
    var event = eventsAt(expiryDate(without, 2), EVENT_MOVE);

    var with = chainWith(event);

    for (int i = 0; i < 2; i++) {
      assertThat(with.expiries().get(i).strikes()).isEqualTo(without.expiries().get(i).strikes());
    }
    assertAddedVariance(without, with, 2, EVENT_MOVE * EVENT_MOVE);
  }

  @Test
  void event_on_or_before_the_session_is_ignored() {
    var session = dateOf(garchPath(), 300);
    var events =
        List.of(
            new ScheduledEventMove(session, EVENT_MOVE),
            new ScheduledEventMove(dateOf(garchPath(), 295), EVENT_MOVE));

    assertThat(chainWith(events)).isEqualTo(chainWith(List.of()));
  }

  @Test
  void event_after_the_last_expiry_is_ignored() {
    var without = chainWith(List.of());
    var last = expiryDate(without, without.expiries().size() - 1);

    assertThat(chainWith(eventsAt(last.plusDays(1), EVENT_MOVE))).isEqualTo(without);
  }

  @Test
  void event_on_the_last_expiry_changes_only_that_expiry() {
    var without = chainWith(List.of());
    int last = without.expiries().size() - 1;

    var with = chainWith(eventsAt(expiryDate(without, last), EVENT_MOVE));

    assertThat(with.expiries().subList(0, last)).isEqualTo(without.expiries().subList(0, last));
    assertThat(with.expiries().get(last)).isNotEqualTo(without.expiries().get(last));
  }

  @Test
  void two_events_add_their_variances() {
    var without = chainWith(List.of());
    var date = expiryDate(without, 2);

    var with = chainWith(eventsAt(date, 0.03, 0.04));

    assertAddedVariance(without, with, 2, 0.03 * 0.03 + 0.04 * 0.04);
  }

  @Test
  void single_expiry_overload_passes_the_events() {
    var without = chainWith(List.of());
    var events = eventsAt(expiryDate(without, 2), EVENT_MOVE);
    var full = chainWith(events);

    for (var expiry : full.expiries()) {
      var filtered = chains().at(ID, garchPath(), 300, FLAT, expiry.expiry(), events);

      assertThat(filtered.expiries()).containsExactly(expiry);
    }
  }

  @Test
  void rejects_null_events() {
    var path = garchPath();
    var chains = chains();
    var expiry = dateOf(path, 300);

    assertThatThrownBy(() -> chains.at(ID, path, 300, FLAT, (List<ScheduledEventMove>) null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, path, 300, FLAT, expiry, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void same_inputs_same_chain_with_events() {
    var events = eventsAt(expiryDate(chainWith(List.of()), 2), EVENT_MOVE);

    assertThat(chainWith(events)).isEqualTo(chainWith(events));
  }
}
