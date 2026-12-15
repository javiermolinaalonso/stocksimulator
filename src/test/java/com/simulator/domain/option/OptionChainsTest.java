package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class OptionChainsTest {

  private static final double R = BlackScholes.DEFAULT_RISK_FREE_RATE;
  private static final int DAYS = 600;
  private static final int[] SESSIONS = {252, 300, 450, 599};
  private static final UUID ID = TestSimulations.ID;
  private static final OptionExpiryCalendar CALENDAR =
      new OptionExpiryCalendar(TradingCalendar.weekdays());
  private static final ImpliedVolatilitySurfaces SURFACES =
      new ImpliedVolatilitySurfaces(EquitySurfaceProfile.standard());

  private static OptionChains chains() {
    return new OptionChains(
        CALENDAR,
        SURFACES,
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
    var chains = chains();
    var result = new ArrayList<OptionChain>();
    for (var path : paths()) {
      for (int session : SESSIONS) {
        result.add(chains.at(ID, path, session, R));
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

        var chain = chains.at(ID, path, session, R);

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

    var chain = chains().at(ID, path, 300, R);

    for (var expiry : chain.expiries()) {
      for (var strike : expiry.strikes()) {
        for (var type : OptionType.values()) {
          var quote = quote(strike, type);
          double iv = surface.volatility(spot, strike.strike(), expiry.expiry(), 0);
          var valuation = BlackScholes.value(type, spot, strike.strike(), expiry.years(), iv, R);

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
  void quotes_are_consistent() {
    for (var chain : allChains()) {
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

  @Test
  void implied_volatility_stays_within_bounds() {
    var chains = chains();
    var flat = TestOptionSeries.fromLogReturns(new double[300]);
    var extreme = TestOptionSeries.constantMagnitude(8.0, 300, 42);
    var all = new ArrayList<>(allChains());
    var flatChains = new ArrayList<OptionChain>();
    var extremeChains = new ArrayList<OptionChain>();
    for (int session : new int[] {252, 300}) {
      flatChains.add(chains.at(ID, new SimulatedPath(0, flat), session, R));
      extremeChains.add(chains.at(ID, new SimulatedPath(0, extreme), session, R));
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

  @Test
  void same_inputs_same_chain() {
    var path = garchPath();
    var fresh = chains().at(ID, path, 450, R);

    var otherChains = chains();
    for (int session = 252; session < 450; session += 10) {
      otherChains.at(ID, enginePath(garch(), 1), session, R);
    }
    var warmed = otherChains.at(ID, enginePath(garch(), 1), 450, R);

    assertThat(warmed).isEqualTo(fresh);
    assertThat(chains().at(ID, path, 450, R)).isEqualTo(fresh);
  }

  @Test
  void same_candles_same_valuation_whatever_the_asset() {
    var path = garchPath();
    var otherId = new UUID(5, 9);
    var otherPath = new SimulatedPath(3, path.candles());
    var reference = chains().at(ID, path, 450, R);

    var otherAsset = chains().at(otherId, path, 450, R);
    var otherIndex = chains().at(ID, otherPath, 450, R);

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

    assertThat(chains().at(ID, other, 300, R)).isEqualTo(chains().at(ID, path, 300, R));
  }

  @Test
  void filters_one_expiry() {
    var path = garchPath();
    var full = chains().at(ID, path, 300, R);

    for (var expiry : full.expiries()) {
      var filtered = chains().at(ID, path, 300, R, expiry.expiry());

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

    assertThatThrownBy(() -> chains.at(ID, path, 300, R, requested))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining(requested.toString())
        .hasMessageContaining("vencimiento");
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 251, DAYS})
  void rejects_a_session_out_of_range(int session) {
    var path = garchPath();
    var chains = chains();

    assertThatThrownBy(() -> chains.at(ID, path, session, R))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_nulls() {
    var path = garchPath();
    var chains = chains();
    var expiry = dateOf(path, 300);

    assertThatThrownBy(() -> chains.at(null, path, 300, R))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, null, 300, R)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, path, 300, R, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(null, path, 300, R, expiry))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(ID, null, 300, R, expiry))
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
  void rejects_a_nan_risk_free_rate() {
    var path = garchPath();
    var chains = chains();

    assertThatThrownBy(() -> chains.at(ID, path, 300, Double.NaN))
        .isInstanceOf(InvalidOptionParametersException.class);
  }
}
