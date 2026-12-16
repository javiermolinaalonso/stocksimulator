package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.event.BaseEventCalendar;
import com.simulator.domain.event.EarningsCalendarParameters;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.BlackScholes;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.ExpiryTenor;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.option.InvalidOptionParametersException;
import com.simulator.domain.option.OptionActivityParameters;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChainExpiry;
import com.simulator.domain.option.OptionChainStrike;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.domain.option.OptionSpreadParameters;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.domain.rates.RateCurve;
import com.simulator.domain.rates.RateSeries;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.InvalidOptionChainRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.FakeEventCalendarRepository;
import com.simulator.support.FakeRateCurveRepository;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class OptionChainServiceTest {

  private static final int DAYS = 300;
  private static final int SESSION_INDEX = 260;
  private static final int HISTORY = CandleVolatility.HISTORY_SESSIONS;
  private static final double R = BlackScholes.DEFAULT_RISK_FREE_RATE;
  private static final RateCurve FLAT = RateCurve.flat(R);
  private static final SimulationConfig CONFIG =
      TestSimulations.config(
          2, DAYS, TestSimulations.gbm(0.08, 0.30).withAssetProfile("global-index"));
  private static final UUID UNKNOWN = UUID.fromString("00000000-0000-0000-0000-000000000099");

  private static final class CountingRepository implements SimulationRepository {
    private final InMemorySimulationRepository delegate = new InMemorySimulationRepository();
    private final AtomicInteger saves = new AtomicInteger();

    @Override
    public void save(SimulationResult result) {
      saves.incrementAndGet();
      delegate.save(result);
    }

    @Override
    public Optional<SimulationResult> findById(UUID id) {
      return delegate.findById(id);
    }

    @Override
    public List<SimulationResult> findAll() {
      return delegate.findAll();
    }
  }

  private final CountingRepository repository = new CountingRepository();
  private final OptionChains chains = chains();
  private final SimulationService simulations = simulations(repository);
  private final SimulationResult simulation = simulations.simulate(CONFIG);
  private final OptionChainService service = service(simulations, new OptionChainProperties(null));

  private static OptionChains chains() {
    return new OptionChains(
        new OptionExpiryCalendar(TradingCalendar.weekdays()),
        new ImpliedVolatilitySurfaces(EquitySurfaceProfile.standard()),
        OptionSpreadParameters.standard(),
        OptionActivityParameters.standard(),
        SeededRandomProvider::new);
  }

  private static SimulationService simulations(SimulationRepository repository) {
    return new SimulationService(
        TestSimulations.engine(),
        repository,
        TestMarketData.sequentialIds(),
        new SimulationProperties(100, 5040));
  }

  private static OptionChainService service(
      SimulationService simulations, OptionChainProperties properties) {
    return service(simulations, properties, new FakeRateCurveRepository());
  }

  private static OptionChainService service(
      SimulationService simulations,
      OptionChainProperties properties,
      FakeRateCurveRepository rates) {
    return new OptionChainService(
        simulations,
        chains(),
        new RateCurveService(rates, properties),
        scheduledEvents(simulations));
  }

  private static OptionChainService transitionalService(
      SimulationService simulations, OptionChainProperties properties) {
    return new OptionChainService(simulations, chains(), properties, scheduledEvents(simulations));
  }

  private static ScheduledEventService scheduledEvents(SimulationService simulations) {
    return new ScheduledEventService(
        simulations,
        new FakeEventCalendarRepository(),
        baseCalendar(),
        TestMarketData.sequentialIds());
  }

  private static BaseEventCalendar baseCalendar() {
    return new BaseEventCalendar(
        EarningsCalendarParameters.standard(),
        TradingCalendar.weekdays(),
        new OptionExpiryCalendar(TradingCalendar.weekdays()));
  }

  private List<Candle> candles(int pathIndex) {
    return simulation.paths().get(pathIndex).candles();
  }

  private LocalDate sessionDate(int pathIndex, int sessionIndex) {
    return candles(pathIndex).get(sessionIndex).date();
  }

  private LocalDate firstDate() {
    return candles(0).get(0).date();
  }

  private LocalDate lastDate() {
    return candles(0).get(DAYS - 1).date();
  }

  private static OptionChainExpiry firstMonthly(OptionChain chain) {
    return chain.expiries().stream()
        .filter(expiry -> expiry.tenor() == ExpiryTenor.MONTHLY)
        .findFirst()
        .orElseThrow();
  }

  private static double atmCallMid(OptionChain chain) {
    return firstMonthly(chain).strikes().stream()
        .min(Comparator.comparingDouble(strike -> Math.abs(strike.strike() - chain.spot())))
        .map(OptionChainStrike::call)
        .orElseThrow()
        .mid();
  }

  private static LocalDate saturdayOnOrAfter(LocalDate date) {
    LocalDate day = date;
    while (day.getDayOfWeek() != DayOfWeek.SATURDAY) {
      day = day.plusDays(1);
    }
    return day;
  }

  @Test
  void returns_the_chain_of_the_requested_session() {
    LocalDate session = sessionDate(1, SESSION_INDEX);

    OptionChainReport report = service.chain(simulation.id(), 1, session);

    assertThat(report.chain())
        .isEqualTo(
            chains.at(simulation.id(), simulation.paths().get(1), SESSION_INDEX, FLAT, List.of()));
    assertThat(report.simulationId()).isEqualTo(simulation.id());
    assertThat(report.ticker()).isEqualTo("ACME");
    assertThat(report.pathIndex()).isEqualTo(1);
  }

  @Test
  void chain_spot_is_the_stored_close() {
    LocalDate session = sessionDate(1, SESSION_INDEX);

    OptionChainReport report = service.chain(simulation.id(), 1, session);

    assertThat(report.chain().spot()).isEqualTo(candles(1).get(SESSION_INDEX).close());
  }

  @Test
  void uses_the_configured_risk_free_rate() {
    LocalDate session = sessionDate(1, SESSION_INDEX);
    OptionChainService configured = service(simulations, new OptionChainProperties(0.05));

    OptionChain byDefault = service.chain(simulation.id(), 1, session).chain();
    OptionChain custom = configured.chain(simulation.id(), 1, session).chain();

    assertThat(custom.riskFreeRate()).isEqualTo(0.05);
    assertThat(atmCallMid(custom)).isGreaterThan(atmCallMid(byDefault));
  }

  @Test
  void filters_one_expiry() {
    LocalDate session = sessionDate(0, SESSION_INDEX);
    OptionChain full = service.chain(simulation.id(), 0, session).chain();
    OptionChainExpiry second = full.expiries().get(1);

    OptionChain filtered = service.chain(simulation.id(), 0, session, second.expiry()).chain();

    assertThat(filtered.expiries()).containsExactly(second);
  }

  @Test
  void same_request_same_chain() {
    LocalDate session = sessionDate(1, SESSION_INDEX);
    OptionChain first = service.chain(simulation.id(), 1, session).chain();

    assertThat(service.chain(simulation.id(), 1, session).chain()).isEqualTo(first);

    IntStream.iterate(HISTORY, index -> index < DAYS, index -> index + 7)
        .forEach(index -> {
          service.chain(simulation.id(), 1, sessionDate(1, index));
          service.chain(simulation.id(), 0, sessionDate(0, index));
        });
    assertThat(service.chain(simulation.id(), 1, session).chain()).isEqualTo(first);

    SimulationService otherSimulations = simulations(new InMemorySimulationRepository());
    SimulationResult other = otherSimulations.simulate(CONFIG);
    OptionChainService otherService = service(otherSimulations, new OptionChainProperties(null));
    assertThat(otherService.chain(other.id(), 1, session).chain()).isEqualTo(first);
  }

  @Test
  void does_not_store_anything() {
    List<SimulationResult> before = repository.findAll();
    LocalDate session = sessionDate(0, SESSION_INDEX);
    assertThat(repository.saves).hasValue(1);

    for (int i = 0; i < 10; i++) {
      service.chain(simulation.id(), i % 2, sessionDate(i % 2, SESSION_INDEX));
      assertThatThrownBy(() -> service.chain(simulation.id(), 5, session))
          .isInstanceOf(ScenarioNotFoundException.class);
    }

    assertThat(repository.saves).hasValue(1);
    assertThat(repository.findAll()).isEqualTo(before);
  }

  @Test
  void rejects_unknown_simulation() {
    assertThatThrownBy(() -> service.chain(UNKNOWN, 0, firstDate()))
        .isInstanceOf(SimulationNotFoundException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 2})
  void rejects_unknown_path(int pathIndex) {
    assertThatThrownBy(() -> service.chain(simulation.id(), pathIndex, firstDate()))
        .isInstanceOf(ScenarioNotFoundException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"saturday", "before-first", "after-last"})
  void rejects_a_date_that_is_not_a_session(String kind) {
    LocalDate date =
        switch (kind) {
          case "saturday" -> saturdayOnOrAfter(sessionDate(0, 10));
          case "before-first" -> firstDate().minusDays(1);
          default -> lastDate().plusDays(1);
        };

    assertThatThrownBy(() -> service.chain(simulation.id(), 0, date))
        .isInstanceOfSatisfying(
            InvalidOptionChainRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo("session");
              assertThat(error.getMessage())
                  .contains(date.toString(), firstDate().toString(), lastDate().toString());
            });
  }

  // Sustituye a rejects_imported_tickers: el origen ya no cambia el resultado.
  @Test
  void imported_ticker_with_enough_history_has_a_chain() {
    SimulationResult imported =
        simulations.storeImported(
            TestMarketData.imported(TestMarketData.id(50), "AAPL", candles(0)));
    LocalDate session = sessionDate(0, SESSION_INDEX);

    OptionChainReport report = service.chain(imported.id(), 0, session);

    assertThat(report.ticker()).isEqualTo("AAPL");
    assertThat(report.chain().spot()).isEqualTo(candles(0).get(SESSION_INDEX).close());
    assertThat(report.chain())
        .isEqualTo(
            chains.at(imported.id(), imported.paths().get(0), SESSION_INDEX, FLAT, List.of()));
  }

  @Test
  void same_candles_same_valuation_whatever_the_model_and_seed() {
    SimulationConfig otherConfig =
        new SimulationConfig(
            "OTHER",
            TestSimulations.START,
            DAYS,
            2,
            7L,
            100.0,
            TestSimulations.gjr(Map.of()).withAssetProfile("global-index"));
    SimulationResult other =
        new SimulationResult(TestMarketData.id(60), otherConfig, simulation.paths());
    repository.save(other);
    LocalDate session = sessionDate(1, SESSION_INDEX);

    OptionChain original = service.chain(simulation.id(), 1, session).chain();
    OptionChain sameCandles = service.chain(other.id(), 1, session).chain();

    assertThat(TestOptionSeries.valuationOnly(sameCandles))
        .isEqualTo(TestOptionSeries.valuationOnly(original));
  }

  @Test
  void rejects_a_session_without_252_previous_sessions() {
    LocalDate tooEarly = sessionDate(0, HISTORY - 1);
    LocalDate firstEligible = sessionDate(0, HISTORY);

    assertThatThrownBy(() -> service.chain(simulation.id(), 0, tooEarly))
        .isInstanceOfSatisfying(
            InvalidOptionChainRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo("session");
              assertThat(error.getMessage())
                  .contains(tooEarly.toString(), "252", firstEligible.toString());
            });
    assertThat(service.chain(simulation.id(), 0, firstEligible).chain().session())
        .isEqualTo(firstEligible);
  }

  @Test
  void rejects_a_short_imported_ticker() {
    SimulationResult imported =
        simulations.storeImported(TestMarketData.imported(TestMarketData.id(51), "AAPL"));

    assertThatThrownBy(() -> service.chain(imported.id(), 0, TestMarketData.FROM))
        .isInstanceOfSatisfying(
            InvalidOptionChainRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo("session");
              assertThat(error.getMessage()).contains("4", "252");
            });
    assertThatThrownBy(() -> service.chain(imported.id(), 5, TestMarketData.FROM))
        .isInstanceOf(ScenarioNotFoundException.class);
  }

  @Test
  void rejects_an_expiry_that_is_not_listed() {
    LocalDate session = sessionDate(0, SESSION_INDEX);
    LocalDate saturday = saturdayOnOrAfter(session.plusDays(10));

    assertThatThrownBy(() -> service.chain(simulation.id(), 0, session, saturday))
        .isInstanceOf(InvalidOptionParametersException.class);
  }

  private static final int EVENT_DAYS = 600;
  private static final int EVENT_SESSION_INDEX = 300;
  private static final long IMPORTED_ID = 500;

  private final BaseEventCalendar base = baseCalendar();
  private final FakeEventCalendarRepository eventRepository = new FakeEventCalendarRepository();
  private final SimulationService eventSimulations = simulations(new CountingRepository());
  private final ScheduledEventService events =
      new ScheduledEventService(
          eventSimulations, eventRepository, base, TestMarketData.sequentialIds());
  private final OptionChainService eventService =
      new OptionChainService(
          eventSimulations,
          chains(),
          new RateCurveService(new FakeRateCurveRepository(), new OptionChainProperties(null)),
          events);

  private SimulationResult simulatedWithProfile(String profileId) {
    return eventSimulations.simulate(
        TestSimulations.config(
            1, EVENT_DAYS, TestSimulations.gbm(0.08, 0.25).withAssetProfile(profileId)));
  }

  private SimulationResult imported() {
    return eventSimulations.storeImported(
        TestMarketData.imported(
            TestMarketData.id(IMPORTED_ID),
            "AAPL",
            TestOptionSeries.constantMagnitude(0.30, EVENT_DAYS, 7)));
  }

  private static LocalDate eventSession(SimulationResult asset) {
    return asset.paths().getFirst().candles().get(EVENT_SESSION_INDEX).date();
  }

  private OptionChain served(SimulationResult asset) {
    return eventService.chain(asset.id(), 0, eventSession(asset)).chain();
  }

  private OptionChain withoutEvents(SimulationResult asset) {
    return chains().at(asset.id(), asset.paths().getFirst(), EVENT_SESSION_INDEX, FLAT, List.of());
  }

  private static double atmVolatility(OptionChainExpiry expiry, double spot) {
    return expiry.strikes().stream()
        .min(Comparator.comparingDouble(strike -> Math.abs(strike.strike() - spot)))
        .orElseThrow()
        .call()
        .impliedVolatility();
  }

  private static void assertAtmVolatilityAbove(
      OptionChain actual, OptionChain reference, int firstAffected) {
    for (int i = firstAffected; i < reference.expiries().size(); i++) {
      assertThat(atmVolatility(actual.expiries().get(i), actual.spot()))
          .isGreaterThan(atmVolatility(reference.expiries().get(i), reference.spot()));
    }
  }

  @Test
  void simulated_stock_chain_includes_its_base_earnings() {
    var stock = simulatedWithProfile("large-cap");
    var session = eventSession(stock);
    var firstEarnings =
        base.of(stock).events().stream()
            .map(ScheduledEvent::date)
            .filter(date -> date.isAfter(session))
            .min(Comparator.naturalOrder())
            .orElseThrow();
    var reference = withoutEvents(stock);
    var actual = served(stock);

    var unaffected =
        (int) reference.expiries().stream().filter(e -> e.expiry().isBefore(firstEarnings)).count();
    assertThat(unaffected).isBetween(1, reference.expiries().size() - 1);
    assertThat(actual.expiries().subList(0, unaffected))
        .isEqualTo(reference.expiries().subList(0, unaffected));
    assertAtmVolatilityAbove(actual, reference, unaffected);
  }

  @Test
  void simulated_index_chain_has_no_event_premium() {
    var index = simulatedWithProfile("global-index");

    assertThat(served(index)).isEqualTo(withoutEvents(index));
  }

  @Test
  void imported_ticker_chain_reflects_a_manual_event() {
    var asset = imported();
    var reference = withoutEvents(asset);
    assertThat(served(asset)).isEqualTo(reference);

    events.add(asset.id(), reference.expiries().get(1).expiry(), ScheduledEventType.NEWS, 0.08);

    var actual = served(asset);
    assertThat(actual.expiries().getFirst()).isEqualTo(reference.expiries().getFirst());
    for (int i = 1; i < reference.expiries().size(); i++) {
      assertThat(actual.expiries().get(i)).isNotEqualTo(reference.expiries().get(i));
    }
    assertAtmVolatilityAbove(actual, reference, 1);
  }

  @Test
  void editing_and_deleting_recompute_the_chain() {
    var asset = imported();
    var reference = withoutEvents(asset);
    var date = reference.expiries().get(1).expiry();
    var added = events.add(asset.id(), date, ScheduledEventType.NEWS, 0.08);
    var small = served(asset);

    events.update(asset.id(), added.id(), date, ScheduledEventType.NEWS, 0.12);

    var edited = served(asset);
    assertAtmVolatilityAbove(edited, small, 1);

    events.delete(asset.id(), added.id());

    assertThat(served(asset)).isEqualTo(reference);
  }

  @Test
  void there_is_no_constructor_without_events() {
    var constructors = OptionChainService.class.getConstructors();

    assertThat(constructors).hasSize(2);
    for (var constructor : constructors) {
      var parameters = constructor.getParameterTypes();
      assertThat(parameters[parameters.length - 1]).isEqualTo(ScheduledEventService.class);
    }
  }

  @Test
  void without_stored_rates_the_chain_is_unchanged() {
    LocalDate session = sessionDate(1, SESSION_INDEX);
    OptionChainService transitional =
        transitionalService(simulations, new OptionChainProperties(null));

    assertThat(service.chain(simulation.id(), 1, session))
        .isEqualTo(transitional.chain(simulation.id(), 1, session));
    assertThat(
            service.chain(
                simulation.id(),
                1,
                session,
                firstMonthly(service.chain(simulation.id(), 1, session).chain()).expiry()))
        .isEqualTo(
            transitional.chain(
                simulation.id(),
                1,
                session,
                firstMonthly(service.chain(simulation.id(), 1, session).chain()).expiry()));
  }

  @Test
  void uses_the_curve_of_the_session() {
    LocalDate session = sessionDate(1, SESSION_INDEX);
    var stored = new FakeRateCurveRepository();
    var irx = RateSeries.IRX.point(session, 42.72);
    var fvx = RateSeries.FVX.point(session, 46.73);
    stored.saveAll(List.of(irx, fvx));
    var curve =
        RateCurve.of(
            List.of(
                new RateCurve.Node(irx.tenorYears(), irx.rate()),
                new RateCurve.Node(fvx.tenorYears(), fvx.rate())));
    OptionChainService withRates = service(simulations, new OptionChainProperties(null), stored);

    OptionChain chain = withRates.chain(simulation.id(), 1, session).chain();

    assertThat(chain.riskFreeRate()).isEqualTo(irx.rate());
    assertThat(chain)
        .isEqualTo(
            chains.at(simulation.id(), simulation.paths().get(1), SESSION_INDEX, curve, List.of()));
    assertThat(chain).isNotEqualTo(service.chain(simulation.id(), 1, session).chain());
    OptionChainExpiry last = chain.expiries().getLast();
    assertThat(last.years()).isGreaterThan(1.0);
    double discount = Math.exp(-curve.rate(last.years()) * last.years());
    for (OptionChainStrike strike : last.strikes()) {
      assertThat(strike.call().mid() - strike.put().mid())
          .isCloseTo(chain.spot() - strike.strike() * discount, within(1e-8 * chain.spot()));
    }
  }

  @Test
  void sessions_before_the_first_point_use_the_configured_rate() {
    LocalDate session = sessionDate(1, SESSION_INDEX);
    var stored = new FakeRateCurveRepository();
    stored.saveAll(List.of(RateSeries.IRX.point(session.plusDays(1), 42.72)));
    OptionChainService withRates = service(simulations, new OptionChainProperties(0.05), stored);

    OptionChain chain = withRates.chain(simulation.id(), 1, session).chain();

    assertThat(chain.riskFreeRate()).isEqualTo(0.05);
    assertThat(chain)
        .isEqualTo(
            chains.at(
                simulation.id(),
                simulation.paths().get(1),
                SESSION_INDEX,
                RateCurve.flat(0.05),
                List.of()));
  }
}
