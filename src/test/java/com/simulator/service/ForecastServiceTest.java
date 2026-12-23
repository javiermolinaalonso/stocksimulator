package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.estimation.EstimationFailedException;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.forecast.Forecast;
import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.InvalidForecastRequestException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.TestCandles;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ForecastServiceTest {

  private static final int DAYS = 300;
  private static final int CUT = 259;
  private static final int HORIZON = 20;
  private static final UUID UNKNOWN = TestMarketData.id(99);
  private static final UUID IMPORTED = TestMarketData.id(50);

  private final SimulationService simulations = simulations();
  private final SimulationResult simulation =
      simulations.simulate(TestSimulations.config(2, DAYS, TestSimulations.gjr(Map.of())));
  private final Forecaster forecaster =
      new Forecaster(
          TradingCalendar.weekdays(), SeededRandomProvider::new, new GjrGarchEstimator());
  private final ForecastService service = new ForecastService(simulations, forecaster);

  private static SimulationService simulations() {
    return new SimulationService(
        TestSimulations.engine(),
        new InMemorySimulationRepository(),
        TestMarketData.sequentialIds(),
        new SimulationProperties(100, 5040));
  }

  private List<Candle> candles(int pathIndex) {
    return simulation.paths().get(pathIndex).candles();
  }

  private LocalDate date(int sessionIndex) {
    return candles(0).get(sessionIndex).date();
  }

  private SimulationResult imported(List<Candle> candles) {
    return simulations.storeImported(TestMarketData.imported(IMPORTED, "AAPL", candles));
  }

  private ForecastReport forecast(
      SimulationResult asset, LocalDate session, ForecastMethod method, int horizon) {
    return service.forecast(asset.id(), 0, session, method.id(), horizon);
  }

  private Forecast expected(UUID id, List<Candle> candles, ForecastMethod method) {
    return forecaster.forecast(id, candles.subList(0, CUT + 1), method, HORIZON);
  }

  private static void assertRejected(Runnable request, String parameter, String... mentioned) {
    assertThatThrownBy(request::run)
        .isInstanceOfSatisfying(
            InvalidForecastRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo(parameter);
              assertThat(error.getMessage()).isNotBlank().contains(mentioned);
            });
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void forecasts_a_simulated_path(ForecastMethod method) {
    ForecastReport report = forecast(simulation, date(CUT), method, HORIZON);

    assertThat(report.simulationId()).isEqualTo(simulation.id());
    assertThat(report.ticker()).isEqualTo("ACME");
    assertThat(report.pathIndex()).isZero();
    assertThat(report.forecast().session()).isEqualTo(date(CUT));
    assertThat(report.forecast().steps()).hasSize(HORIZON);
    assertThat(report.forecast()).isEqualTo(expected(simulation.id(), candles(0), method));
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void forecasts_an_imported_ticker(ForecastMethod method) {
    SimulationResult asset = imported(candles(0));

    ForecastReport report = forecast(asset, date(CUT), method, HORIZON);

    assertThat(report.simulationId()).isEqualTo(asset.id());
    assertThat(report.ticker()).isEqualTo("AAPL");
    assertThat(report.pathIndex()).isZero();
    assertThat(report.forecast().session()).isEqualTo(date(CUT));
    assertThat(report.forecast().steps()).hasSize(HORIZON);
    assertThat(report.forecast()).isEqualTo(expected(asset.id(), candles(0), method));
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void the_future_does_not_change_the_forecast(ForecastMethod method) {
    List<Candle> tripled =
        Stream.concat(
                candles(0).subList(0, CUT + 1).stream(),
                candles(0).subList(CUT + 1, DAYS).stream()
                    .map(candle ->
                        new Candle(
                            candle.date(),
                            candle.open() * 3,
                            candle.high() * 3,
                            candle.low() * 3,
                            candle.close() * 3,
                            candle.volume())))
            .toList();

    List<Forecast> forecasts =
        Stream.of(candles(0).subList(0, CUT + 1), candles(0), tripled)
            .map(history -> {
              SimulationService isolated = simulations();
              SimulationResult asset =
                  isolated.storeImported(TestMarketData.imported(IMPORTED, "AAPL", history));
              return new ForecastService(isolated, forecaster)
                  .forecast(asset.id(), 0, date(CUT), method.id(), HORIZON)
                  .forecast();
            })
            .toList();

    assertThat(forecasts.get(1)).isEqualTo(forecasts.get(0));
    assertThat(forecasts.get(2)).isEqualTo(forecasts.get(0));
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void same_request_same_report(ForecastMethod method) {
    ForecastReport first = forecast(simulation, date(CUT), method, HORIZON);

    assertThat(forecast(simulation, date(CUT), method, HORIZON)).isEqualTo(first);
  }

  @Test
  void uses_the_requested_path() {
    for (int path = 0; path < 2; path++) {
      ForecastReport report =
          service.forecast(simulation.id(), path, date(CUT), ForecastMethod.GBM.id(), HORIZON);

      assertThat(report.pathIndex()).isEqualTo(path);
      assertThat(report.forecast().lastClose()).isEqualTo(candles(path).get(CUT).close());
    }
    assertThat(candles(1).get(CUT).close()).isNotEqualTo(candles(0).get(CUT).close());
  }

  @ParameterizedTest
  @ValueSource(strings = {"saturday", "before-first", "after-last"})
  void rejects_a_date_that_is_not_a_session(String kind) {
    LocalDate requested =
        switch (kind) {
          case "saturday" -> {
            LocalDate day = date(CUT);
            while (day.getDayOfWeek() != DayOfWeek.SATURDAY) {
              day = day.plusDays(1);
            }
            yield day;
          }
          case "before-first" -> date(0).minusDays(1);
          default -> date(DAYS - 1).plusDays(1);
        };

    assertRejected(
        () -> forecast(simulation, requested, ForecastMethod.GBM, HORIZON),
        "session",
        requested.toString(),
        date(0).toString(),
        date(DAYS - 1).toString());
  }

  @ParameterizedTest
  @CsvSource({"GBM, 60", "GJR_GARCH_T, 252"})
  void rejects_a_cut_without_enough_history(ForecastMethod method, int minimum) {
    LocalDate tooEarly = date(minimum - 2);
    LocalDate firstValid = date(minimum - 1);

    assertRejected(
        () -> forecast(simulation, tooEarly, method, HORIZON),
        "session",
        String.valueOf(minimum),
        firstValid.toString());
    assertThat(forecast(simulation, firstValid, method, HORIZON).forecast().session())
        .isEqualTo(firstValid);
  }

  @ParameterizedTest
  @CsvSource({"GBM, 60", "GJR_GARCH_T, 252"})
  void proposes_the_last_session_when_the_series_has_exactly_the_minimum(
      ForecastMethod method, int minimum) {
    SimulationResult asset = imported(candles(0).subList(0, minimum));

    assertRejected(
        () -> forecast(asset, date(minimum - 2), method, HORIZON),
        "session",
        date(minimum - 1).toString());
  }

  @Test
  void rejects_a_series_that_is_too_short() {
    SimulationResult asset = imported(candles(0).subList(0, 40));

    assertThatThrownBy(() -> forecast(asset, date(20), ForecastMethod.GBM, HORIZON))
        .isInstanceOfSatisfying(
            InvalidForecastRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo("session");
              assertThat(error.getMessage()).contains("40", "60");
              assertThat(candles(0).subList(0, 40))
                  .extracting(Candle::date)
                  .filteredOn(day -> !day.equals(date(20)))
                  .allSatisfy(day -> assertThat(error.getMessage()).doesNotContain(day.toString()));
            });
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 61})
  void rejects_a_horizon_outside_1_to_60(int horizon) {
    assertRejected(
        () -> forecast(simulation, date(CUT), ForecastMethod.GBM, horizon),
        "horizon",
        String.valueOf(Forecaster.MAX_HORIZON));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 60})
  void accepts_the_horizon_limits(int horizon) {
    assertThat(forecast(simulation, date(CUT), ForecastMethod.GBM, horizon).forecast().steps())
        .hasSize(horizon);
  }

  @Test
  void rejects_an_unknown_model() {
    assertThatThrownBy(() -> service.forecast(simulation.id(), 0, date(CUT), "heston", HORIZON))
        .isInstanceOf(UnknownPriceModelException.class);
  }

  @Test
  void propagates_a_failed_estimation() {
    SimulationResult asset = imported(TestCandles.flat(260, 100.0));
    LocalDate last = asset.paths().getFirst().candles().getLast().date();

    assertThatThrownBy(() -> forecast(asset, last, ForecastMethod.GJR_GARCH_T, HORIZON))
        .isInstanceOf(EstimationFailedException.class);
  }

  @Test
  void unknown_simulation() {
    assertThatThrownBy(
            () -> service.forecast(UNKNOWN, 0, date(CUT), ForecastMethod.GBM.id(), HORIZON))
        .isInstanceOf(SimulationNotFoundException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 2})
  void unknown_path(int pathIndex) {
    assertThatThrownBy(() ->
            service.forecast(
                simulation.id(), pathIndex, date(CUT), ForecastMethod.GBM.id(), HORIZON))
        .isInstanceOf(ScenarioNotFoundException.class);
  }
}
