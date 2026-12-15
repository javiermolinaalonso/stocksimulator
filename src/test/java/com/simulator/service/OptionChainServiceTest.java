package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.BlackScholes;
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
import com.simulator.domain.option.VolatilitySurfaceProfiles;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.InvalidOptionChainRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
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

  private static final int DAYS = 120;
  private static final int SESSION_INDEX = 60;
  private static final double R = BlackScholes.DEFAULT_RISK_FREE_RATE;
  private static final SimulationConfig CONFIG =
      TestSimulations.config(2, DAYS, TestSimulations.gbm(0.08, 0.30));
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
  private final SimulationEngine engine = TestSimulations.engine();
  private final OptionChains chains = chains();
  private final SimulationService simulations = simulations(repository);
  private final SimulationResult simulation = simulations.simulate(CONFIG);
  private final OptionChainService service = service(simulations, new OptionChainProperties(null));

  private static OptionChains chains() {
    return new OptionChains(
        new OptionExpiryCalendar(TradingCalendar.weekdays()),
        new ImpliedVolatilitySurfaces(PriceModels.standard(), VolatilitySurfaceProfiles.standard()),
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
    return new OptionChainService(simulations, TestSimulations.engine(), chains(), properties);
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
        .isEqualTo(chains.at(CONFIG, engine.tracePath(CONFIG, 1), SESSION_INDEX, R));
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

    IntStream.iterate(0, index -> index < DAYS, index -> index + 7)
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

  @ParameterizedTest
  @ValueSource(ints = {0, 5})
  void rejects_imported_tickers(int pathIndex) {
    SimulationResult imported =
        simulations.storeImported(TestMarketData.imported(TestMarketData.id(50), "AAPL"));

    assertThatThrownBy(() -> service.chain(imported.id(), pathIndex, LocalDate.of(2020, 1, 1)))
        .isInstanceOfSatisfying(
            InvalidOptionChainRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo("simulationId");
              assertThat(error.getMessage()).contains("AAPL");
            });
  }

  @Test
  void rejects_an_expiry_that_is_not_listed() {
    LocalDate session = sessionDate(0, SESSION_INDEX);
    LocalDate saturday = saturdayOnOrAfter(session.plusDays(10));

    assertThatThrownBy(() -> service.chain(simulation.id(), 0, session, saturday))
        .isInstanceOf(InvalidOptionParametersException.class);
  }
}
