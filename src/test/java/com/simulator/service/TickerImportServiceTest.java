package com.simulator.service;

import static com.simulator.support.TestMarketData.FROM;
import static com.simulator.support.TestMarketData.TO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.market.MarketDataNotConfiguredException;
import com.simulator.domain.market.MarketDataRateLimitedException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.TickerNotInPlanException;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.domain.model.SimulationResult;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.InvalidTickerImportException;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.FakeMarketDataSource;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class TickerImportServiceTest {

  private static final String INVALID_TICKER =
      "El ticker debe tener entre 1 y 20 caracteres: letras, números, punto, guion, ^ o =.";
  private static final String TO_NOT_AFTER_FROM = "La fecha «hasta» debe ser posterior a «desde».";
  private static final String TO_AFTER_TODAY = "La fecha «hasta» no puede ser posterior a hoy.";
  private static final String MORE_THAN_TWENTY_YEARS = "El periodo no puede superar 20 años.";
  private static final String NO_SESSIONS = "No hay sesiones con datos en ese periodo.";

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

  private final FakeMarketDataSource source = new FakeMarketDataSource();
  // Un único generador para los dos servicios: así una simulación y una importación nunca
  // comparten id.
  private final IdGenerator ids = TestMarketData.sequentialIds();
  private final SimulationService simulations =
      new SimulationService(
          TestSimulations.engine(),
          new InMemorySimulationRepository(),
          ids,
          new SimulationProperties(100, 5040));
  private final TickerImportService importer =
      new TickerImportService(source, simulations, ids, TestMarketData.CLOCK);

  @Test
  void imports_adjusted_candles_as_a_single_stored_path() {
    SimulationResult result = importer.importTicker("AAPL", FROM, TO);

    assertThat(result).isEqualTo(TestMarketData.imported(TestMarketData.id(1), "AAPL"));
    assertThat(result.config().startDate()).isEqualTo(FROM);
    assertThat(result.config().days()).isEqualTo(4);
    assertThat(result.config().paths()).isEqualTo(1);
    assertThat(result.config().seed()).isZero();
    assertThat(result.config().initialPrice()).isEqualTo(100.0);
    assertThat(result.config().annualDrift()).isZero();
    assertThat(result.config().annualVolatility()).isZero();
    assertThat(result.paths().getFirst().candles()).isEqualTo(TestMarketData.AAPL_CANDLES);
    assertThat(simulations.findById(result.id())).isEqualTo(result);
  }

  @Test
  void normalizes_the_ticker() {
    SimulationResult result = importer.importTicker(" aapl ", FROM, TO);

    assertThat(source.lastRequest().symbol()).isEqualTo("AAPL");
    assertThat(result.config().ticker()).isEqualTo("AAPL");
    assertThat(result.origin()).isEqualTo(TestMarketData.imported(result.id(), "AAPL").origin());
  }

  @ParameterizedTest
  @ValueSource(strings = {"SAN.MC", "BMW.DE", "^GSPC", "BRK-B"})
  void accepts_yahoo_symbols(String symbol) {
    SimulationResult result = importer.importTicker(symbol, FROM, TO);

    assertThat(source.lastRequest().symbol()).isEqualTo(symbol);
    assertThat(result.config().ticker()).isEqualTo(symbol);
  }

  @Test
  void passes_the_requested_period_to_the_source() {
    importer.importTicker("AAPL", FROM, TO);

    assertThat(source.lastRequest()).isEqualTo(new FakeMarketDataSource.Request("AAPL", FROM, TO));
  }

  static Stream<String> invalidTickers() {
    return Stream.of("", "   ", "AA PL", "AAPL$", "A".repeat(21));
  }

  @ParameterizedTest
  @MethodSource("invalidTickers")
  void rejects_an_invalid_ticker(String ticker) {
    assertRejectedWithoutFetching(
        () -> importer.importTicker(ticker, FROM, TO), "ticker", INVALID_TICKER);
  }

  static Stream<LocalDate> fromNotBeforeTo() {
    return Stream.of(TO, TO.plusDays(1));
  }

  @ParameterizedTest
  @MethodSource("fromNotBeforeTo")
  void rejects_from_not_before_to(LocalDate from) {
    assertRejectedWithoutFetching(
        () -> importer.importTicker("AAPL", from, TO), "to", TO_NOT_AFTER_FROM);
  }

  @Test
  void rejects_to_after_today() {
    assertRejectedWithoutFetching(
        () -> importer.importTicker("AAPL", FROM, TODAY.plusDays(1)), "to", TO_AFTER_TODAY);
  }

  @Test
  void accepts_to_equal_to_today() {
    importer.importTicker("AAPL", FROM, TODAY);

    assertThat(source.calls("AAPL")).isEqualTo(1);
  }

  @Test
  void today_comes_from_the_clock_zone() {
    // 23:30 UTC del 7 son las 00:30 del 8 en Madrid.
    Clock madrid = Clock.fixed(Instant.parse("2026-12-07T23:30:00Z"), ZoneId.of("Europe/Madrid"));
    TickerImportService madridImporter = new TickerImportService(source, simulations, ids, madrid);

    madridImporter.importTicker("AAPL", FROM, LocalDate.of(2026, 12, 8));

    assertThat(source.calls("AAPL")).isEqualTo(1);
  }

  @Test
  void rejects_more_than_twenty_years() {
    assertRejectedWithoutFetching(
        () -> importer.importTicker("AAPL", LocalDate.of(2006, 12, 6), TODAY),
        "from",
        MORE_THAN_TWENTY_YEARS);
  }

  @Test
  void accepts_exactly_twenty_years() {
    importer.importTicker("AAPL", LocalDate.of(2006, 12, 7), TODAY);

    assertThat(source.calls("AAPL")).isEqualTo(1);
  }

  @Test
  void validates_the_ticker_before_the_period() {
    assertRejectedWithoutFetching(
        () -> importer.importTicker("AA PL", TO, FROM), "ticker", INVALID_TICKER);
  }

  @Test
  void checks_the_order_of_the_dates_before_today() {
    assertRejectedWithoutFetching(
        () -> importer.importTicker("AAPL", TODAY.plusDays(3), TODAY.plusDays(2)),
        "to",
        TO_NOT_AFTER_FROM);
  }

  @Test
  void checks_today_before_the_twenty_years() {
    assertRejectedWithoutFetching(
        () -> importer.importTicker("AAPL", LocalDate.of(2000, 1, 3), TODAY.plusDays(1)),
        "to",
        TO_AFTER_TODAY);
  }

  @Test
  void rejects_a_period_without_sessions() {
    InvalidTickerImportException error =
        catchThrowableOfType(
            InvalidTickerImportException.class,
            () -> importer.importTicker(FakeMarketDataSource.EMPTY, FROM, TO));

    assertThat(error.field()).isEqualTo("from");
    assertThat(error).hasMessage(NO_SESSIONS);
    assertThat(simulations.findAll()).isEmpty();
  }

  @Test
  void propagates_unknown_ticker_and_stores_nothing() {
    UnknownTickerException error =
        catchThrowableOfType(
            UnknownTickerException.class,
            () -> importer.importTicker(FakeMarketDataSource.UNKNOWN, FROM, TO));

    assertThat(error.symbol()).isEqualTo("ZZZZ");
    assertThat(simulations.findAll()).isEmpty();
  }

  @Test
  void propagates_an_unavailable_source_and_stores_nothing() {
    MarketDataUnavailableException error =
        catchThrowableOfType(
            MarketDataUnavailableException.class,
            () -> importer.importTicker(FakeMarketDataSource.UNAVAILABLE, FROM, TO));

    assertThat(error).isNotNull();
    assertThat(simulations.findAll()).isEmpty();
  }

  static Stream<Arguments> sourceErrors() {
    return Stream.of(
        arguments(FakeMarketDataSource.NOT_CONFIGURED, MarketDataNotConfiguredException.class),
        arguments(FakeMarketDataSource.RATE_LIMITED, MarketDataRateLimitedException.class),
        arguments(FakeMarketDataSource.NOT_IN_PLAN, TickerNotInPlanException.class));
  }

  @ParameterizedTest
  @MethodSource("sourceErrors")
  void propagates_source_errors_without_storing_anything(
      String symbol, Class<? extends RuntimeException> expected) {
    Throwable error = catchThrowable(() -> importer.importTicker(symbol, FROM, TO));

    assertThat(error).isExactlyInstanceOf(expected);
    if (error instanceof TickerNotInPlanException notInPlan) {
      assertThat(notInPlan.symbol()).isEqualTo("NOPLAN");
    }
    assertThat(simulations.findAll()).isEmpty();
  }

  // La falta de clave solo se señala cuando el formulario es válido.
  @Test
  void checks_the_period_before_asking_the_source() {
    InvalidTickerImportException error =
        catchThrowableOfType(
            InvalidTickerImportException.class,
            () -> importer.importTicker(FakeMarketDataSource.NOT_CONFIGURED, TO, FROM));

    assertThat(error).isNotNull();
    assertThat(error.field()).isEqualTo("to");
    assertThat(source.calls(FakeMarketDataSource.NOT_CONFIGURED)).isZero();
  }

  @Test
  void reimport_replaces_the_previous_copy() {
    SimulationResult first = importer.importTicker("AAPL", FROM, TO);

    importer.importTicker("AAPL", FROM, LocalDate.of(2025, 1, 3));

    assertThat(simulations.findAll())
        .singleElement()
        .satisfies(stored -> {
          assertThat(stored.id()).isEqualTo(first.id());
          assertThat(stored.config().days()).isEqualTo(2);
        });
  }

  @Test
  void real_ticker_named_like_a_generated_one_is_suffixed() {
    simulations.simulate(TestSimulations.config(1, 5).withTicker("AAPL"));

    SimulationResult imported = importer.importTicker("AAPL", FROM, TO);
    SimulationResult reimported = importer.importTicker("AAPL", FROM, TO);

    assertThat(imported.config().ticker()).isEqualTo("AAPL-001");
    assertThat(reimported.config().ticker()).isEqualTo("AAPL-001");
    assertThat(simulations.findAll()).hasSize(2);
  }

  @Test
  void generated_and_real_assets_share_the_watchlist() {
    SimulationResult generated = simulations.simulate(TestSimulations.config(1, 5));
    SimulationResult imported = importer.importTicker("AAPL", FROM, TO);

    assertThat(simulations.findAll()).containsExactly(imported, generated);
  }

  @Test
  void repeated_backtest_on_a_real_ticker_is_identical_and_never_fetches_again() {
    ScriptedStrategy strategy = ScriptedStrategy.of(".BS.");
    BacktestService backtests =
        new BacktestService(simulations, new StrategyCatalog(List.of(strategy)));
    SimulationResult imported = importer.importTicker("AAPL", FROM, TO);
    BacktestSettings settings = new BacktestSettings(10_000, 0);

    BacktestResult first = backtests.run(imported.id(), 0, "scripted", Map.of(), settings);
    BacktestResult second = backtests.run(imported.id(), 0, "scripted", Map.of(), settings);

    assertThat(second).isEqualTo(first);
    assertThat(strategy.receivedCandles()).isEqualTo(TestMarketData.AAPL_CANDLES);
    assertThat(source.calls("AAPL")).isEqualTo(1);
  }

  private void assertRejectedWithoutFetching(ThrowingCallable call, String field, String message) {
    InvalidTickerImportException error =
        catchThrowableOfType(InvalidTickerImportException.class, call);

    assertThat(error).isNotNull();
    assertThat(error.field()).isEqualTo(field);
    assertThat(error).hasMessage(message);
    assertThat(source.totalCalls()).isZero();
    assertThat(simulations.findAll()).isEmpty();
  }
}
