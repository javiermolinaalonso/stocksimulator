package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.PathWithVolatility;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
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
  private static final int[] SESSIONS = {0, 37, 150, 299};
  private static final OptionExpiryCalendar CALENDAR =
      new OptionExpiryCalendar(TradingCalendar.weekdays());
  private static final ImpliedVolatilitySurfaces SURFACES =
      new ImpliedVolatilitySurfaces(PriceModels.standard(), VolatilitySurfaceProfiles.standard());

  private static OptionChains chains() {
    return new OptionChains(
        CALENDAR,
        SURFACES,
        OptionSpreadParameters.standard(),
        OptionActivityParameters.standard(),
        SeededRandomProvider::new);
  }

  private static PriceModelSettings garch() {
    return PriceModels.standard().settings("gjr-garch-t", Map.of());
  }

  private static List<SimulationConfig> configs() {
    return List.of(
        TestSimulations.config(2, 300, TestSimulations.gbm(0.08, 0.30)),
        TestSimulations.config(2, 300, garch()));
  }

  private static PathWithVolatility trace(SimulationConfig config, int pathIndex) {
    return TestSimulations.engine().tracePath(config, pathIndex);
  }

  private static LocalDate dateOf(PathWithVolatility trace, int session) {
    return trace.path().candles().get(session).date();
  }

  private static double closeOf(PathWithVolatility trace, int session) {
    return trace.path().candles().get(session).close();
  }

  private static OptionQuote quote(OptionChainStrike strike, OptionType type) {
    return type == OptionType.CALL ? strike.call() : strike.put();
  }

  private static List<OptionChain> allChains() {
    var chains = chains();
    var result = new ArrayList<OptionChain>();
    for (var config : configs()) {
      var trace = trace(config, 1);
      for (int session : SESSIONS) {
        result.add(chains.at(config, trace, session, R));
      }
    }
    return result;
  }

  @Test
  void lists_the_calendar_expiries_with_the_grid_strikes() {
    var chains = chains();
    for (var config : configs()) {
      var trace = trace(config, 1);
      for (int session : SESSIONS) {
        var date = dateOf(trace, session);
        double spot = closeOf(trace, session);

        var chain = chains.at(config, trace, session, R);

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
    var config = configs().get(1);
    var trace = trace(config, 1);
    double spot = closeOf(trace, 150);
    var surface = SURFACES.at(config, trace, 150, List.of());

    var chain = chains().at(config, trace, 150, R);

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
  void same_chain_whatever_was_computed_before() {
    var config = TestSimulations.config(3, 400, garch());
    var fresh = chains().at(config, trace(config, 1), 300, R);

    var otherChains = chains();
    var otherTrace = trace(config, 1);
    for (int session = 0; session < 300; session += 10) {
      otherChains.at(config, otherTrace, session, R);
    }
    var warmed = otherChains.at(config, otherTrace, 300, R);

    assertThat(warmed).isEqualTo(fresh);

    var moreConfig = TestSimulations.config(5, 400, garch());
    assertThat(chains().at(moreConfig, trace(moreConfig, 1), 300, R)).isEqualTo(fresh);

    assertThat(chains().at(config, trace(config, 2), 300, R)).isNotEqualTo(fresh);
  }

  @Test
  void filters_one_expiry() {
    var config = configs().get(1);
    var trace = trace(config, 1);
    var full = chains().at(config, trace, 150, R);

    for (var expiry : full.expiries()) {
      var filtered = chains().at(config, trace, 150, R, expiry.expiry());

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
    var config = configs().get(1);
    var trace = trace(config, 1);
    var requested = request.apply(dateOf(trace, 150));
    var chains = chains();

    assertThatThrownBy(() -> chains.at(config, trace, 150, R, requested))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining(requested.toString())
        .hasMessageContaining("vencimiento");
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 300})
  void rejects_a_session_out_of_range(int session) {
    var config = configs().get(1);
    var trace = trace(config, 1);
    var chains = chains();

    assertThatThrownBy(() -> chains.at(config, trace, session, R))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_nulls() {
    var config = configs().get(1);
    var trace = trace(config, 1);
    var chains = chains();
    var expiry = dateOf(trace, 150);

    assertThatThrownBy(() -> chains.at(null, trace, 150, R))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(config, null, 150, R))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(config, trace, 150, R, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(null, trace, 150, R, expiry))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> chains.at(config, null, 150, R, expiry))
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
    var config = configs().get(1);
    var trace = trace(config, 1);
    var chains = chains();

    assertThatThrownBy(() -> chains.at(config, trace, 150, Double.NaN))
        .isInstanceOf(InvalidOptionParametersException.class);
  }
}
