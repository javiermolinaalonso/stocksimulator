package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.forecast.PercentileBand;
import com.simulator.domain.forecast.PriceDistribution;
import com.simulator.domain.forecast.PriceInterval;
import com.simulator.domain.forecast.range.RangeIntervals;
import com.simulator.domain.forecast.range.RangeOutcome;
import com.simulator.domain.forecast.range.RangeSummary;
import com.simulator.domain.forecast.range.RangeValidation;
import com.simulator.domain.forecast.walkforward.Exclusions;
import com.simulator.domain.forecast.walkforward.WalkForward;
import com.simulator.domain.forecast.walkforward.WalkForwardPlan;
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
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class RangeValidationServiceTest {

  private static final int DAYS = 300;
  private static final int CUT = 259;
  private static final int LAST_CUT = CUT + 2;
  private static final int HORIZON = 20;
  private static final int INNER = 50;
  private static final int OUTER = 90;
  private static final UUID UNKNOWN = TestMarketData.id(99);
  private static final UUID IMPORTED = TestMarketData.id(50);

  private final SimulationService simulations = simulations();
  private final SimulationResult simulation = simulations.simulate(TestSimulations.config(2, DAYS));
  private final Forecaster forecaster =
      new Forecaster(
          TradingCalendar.weekdays(), SeededRandomProvider::new, new GjrGarchEstimator());
  private final RangeValidationService service = service(simulations);

  private static SimulationService simulations() {
    return new SimulationService(
        TestSimulations.engine(),
        new InMemorySimulationRepository(),
        TestMarketData.sequentialIds(),
        new SimulationProperties(100, 5040));
  }

  private RangeValidationService service(SimulationService source) {
    return new RangeValidationService(source, new WalkForward(forecaster));
  }

  // Cualquier estimación revienta: un rechazo que llegue después de empezar a calcular no pasa.
  private RangeValidationService serviceThatCannotCompute() {
    Forecaster unusable =
        new Forecaster(
            TradingCalendar.weekdays(),
            seed -> {
              throw new AssertionError("a cut was computed before validating the request");
            },
            new GjrGarchEstimator());
    return new RangeValidationService(simulations, new WalkForward(unusable));
  }

  private List<Candle> candles(int pathIndex) {
    return simulation.paths().get(pathIndex).candles();
  }

  private LocalDate date(int sessionIndex) {
    return candles(0).get(sessionIndex).date();
  }

  private static SimulationResult imported(SimulationService target, List<Candle> candles) {
    return target.storeImported(TestMarketData.imported(IMPORTED, "AAPL", candles));
  }

  private static RangeValidationQuery query(
      UUID id, LocalDate from, LocalDate to, ForecastMethod method, int horizon) {
    return new RangeValidationQuery(id, 0, from, to, method.id(), horizon, INNER, OUTER);
  }

  private RangeValidationQuery threeCuts(UUID id, ForecastMethod method) {
    return query(id, date(CUT), date(LAST_CUT), method, HORIZON);
  }

  private RangeValidationQuery gbm(LocalDate from, LocalDate to, int horizon) {
    return query(simulation.id(), from, to, ForecastMethod.GBM, horizon);
  }

  private static void assertRejected(Runnable request, String parameter, String... mentioned) {
    assertThatThrownBy(request::run)
        .isInstanceOfSatisfying(
            InvalidForecastRequestException.class,
            error -> {
              assertThat(error.parameter()).isEqualTo(parameter);
              assertThat(error.getMessage()).isNotBlank();
              // contains() rechaza una lista vacía, y varios rechazos no exigen ningún texto.
              for (String text : mentioned) {
                assertThat(error.getMessage()).contains(text);
              }
            });
  }

  private void assertThreeCutsEvaluated(RangeValidationReport report, ForecastMethod method) {
    assertThat(report.pathIndex()).isZero();
    assertThat(report.plan())
        .isEqualTo(new WalkForwardPlan(date(CUT), date(LAST_CUT), method, HORIZON));
    assertThat(report.exclusions()).isEqualTo(new Exclusions(0, 0, 0));
    assertThat(report.validation().intervals()).isEqualTo(new RangeIntervals(INNER, OUTER));
    assertThat(report.validation().total().cases()).isEqualTo(3);
    assertThat(report.validation().outcomes())
        .extracting(RangeOutcome::cutDate)
        .containsExactly(date(CUT), date(CUT + 1), date(LAST_CUT));
    assertThat(report.validation())
        .isEqualTo(
            RangeValidation.of(
                report.validation().outcomes(), new RangeIntervals(INNER, OUTER), HORIZON));
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void validates_a_simulated_path(ForecastMethod method) {
    RangeValidationReport report = service.validate(threeCuts(simulation.id(), method));

    assertThat(report.simulationId()).isEqualTo(simulation.id());
    assertThat(report.ticker()).isEqualTo("ACME");
    assertThreeCutsEvaluated(report, method);
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void validates_an_imported_ticker(ForecastMethod method) {
    SimulationResult asset = imported(simulations, candles(0));

    RangeValidationReport report = service.validate(threeCuts(asset.id(), method));

    assertThat(report.simulationId()).isEqualTo(asset.id());
    assertThat(report.ticker()).isEqualTo("AAPL");
    assertThreeCutsEvaluated(report, method);
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void each_band_is_the_forecasting_band(ForecastMethod method) {
    ForecastService forecasting = new ForecastService(simulations, forecaster);

    List<RangeOutcome> outcomes =
        service.validate(threeCuts(simulation.id(), method)).validation().outcomes();

    assertThat(outcomes).hasSize(3);
    for (int i = 0; i < outcomes.size(); i++) {
      RangeOutcome outcome = outcomes.get(i);
      PercentileBand expected =
          forecasting
              .forecast(simulation.id(), 0, outcome.cutDate(), method.id(), HORIZON)
              .forecast()
              .steps()
              .getLast()
              .price();
      assertThat(outcome.inner()).isEqualTo(new PriceInterval(expected.p25(), expected.p75()));
      assertThat(outcome.outer()).isEqualTo(new PriceInterval(expected.p5(), expected.p95()));
      assertThat(outcome.cutClose()).isEqualTo(candles(0).get(CUT + i).close());
      assertThat(outcome.expiryDate()).isEqualTo(date(CUT + i + HORIZON));
      assertThat(outcome.finalClose()).isEqualTo(candles(0).get(CUT + i + HORIZON).close());
    }
  }

  @Test
  void uses_the_requested_intervals() {
    PriceDistribution distribution =
        forecaster.distributionAt(
            simulation.id(), candles(0).subList(0, CUT + 1), ForecastMethod.GBM, HORIZON);

    RangeValidation validation =
        service
            .validate(
                new RangeValidationQuery(
                    simulation.id(),
                    0,
                    date(CUT),
                    date(CUT),
                    ForecastMethod.GBM.id(),
                    HORIZON,
                    30,
                    80))
            .validation();

    assertThat(validation.intervals()).isEqualTo(new RangeIntervals(30, 80));
    assertThat(validation.outcomes())
        .singleElement()
        .satisfies(outcome -> {
          assertThat(outcome.inner()).isEqualTo(distribution.interval(30));
          assertThat(outcome.outer()).isEqualTo(distribution.interval(80));
        });
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void the_future_does_not_change_the_bands(ForecastMethod method) {
    List<Candle> tripled =
        Stream.concat(
                candles(0).subList(0, LAST_CUT + 1).stream(),
                candles(0).subList(LAST_CUT + 1, DAYS).stream()
                    .map(candle ->
                        new Candle(
                            candle.date(),
                            candle.open() * 3,
                            candle.high() * 3,
                            candle.low() * 3,
                            candle.close() * 3,
                            candle.volume())))
            .toList();

    List<List<RangeOutcome>> runs =
        Stream.of(candles(0), tripled)
            .map(series -> {
              SimulationService isolated = simulations();
              SimulationResult asset = imported(isolated, series);
              return service(isolated)
                  .validate(threeCuts(asset.id(), method))
                  .validation()
                  .outcomes();
            })
            .toList();

    assertThat(runs.get(1)).hasSize(3);
    for (int i = 0; i < 3; i++) {
      RangeOutcome original = runs.get(0).get(i);
      RangeOutcome changed = runs.get(1).get(i);
      assertThat(changed.inner()).isEqualTo(original.inner());
      assertThat(changed.outer()).isEqualTo(original.outer());
      assertThat(changed.recentVolatility()).isEqualTo(original.recentVolatility());
      assertThat(changed.finalClose()).isNotEqualTo(original.finalClose());
    }
  }

  @Test
  void reports_excluded_cuts() {
    int minimum = ForecastMethod.GBM.minimumSessions();

    RangeValidationReport report = service.validate(gbm(date(0), date(DAYS - 1), HORIZON));

    int evaluated = DAYS - (minimum - 1) - HORIZON;
    assertThat(report.exclusions()).isEqualTo(new Exclusions(minimum - 1, HORIZON, 0));
    assertThat(report.validation().total().cases()).isEqualTo(evaluated);
    assertThat(report.validation().outcomes()).hasSize(evaluated);
    assertThat(report.validation().outcomes().getFirst().cutDate()).isEqualTo(date(minimum - 1));
    assertThat(report.validation().outcomes().getLast().cutDate())
        .isEqualTo(date(DAYS - 1 - HORIZON));
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void same_query_same_report(ForecastMethod method) {
    RangeValidationQuery query = threeCuts(simulation.id(), method);

    RangeValidationReport first = service.validate(query);

    assertThat(service.validate(query)).isEqualTo(first);
  }

  @Test
  void uses_the_requested_path() {
    for (int path = 0; path < 2; path++) {
      RangeValidationReport report =
          service.validate(
              new RangeValidationQuery(
                  simulation.id(),
                  path,
                  date(CUT),
                  date(CUT),
                  ForecastMethod.GBM.id(),
                  HORIZON,
                  INNER,
                  OUTER));

      assertThat(report.pathIndex()).isEqualTo(path);
      assertThat(report.validation().outcomes())
          .singleElement()
          .extracting(RangeOutcome::cutClose)
          .isEqualTo(candles(path).get(CUT).close());
    }
    assertThat(candles(1).get(CUT).close()).isNotEqualTo(candles(0).get(CUT).close());
  }

  @Test
  void rejects_a_period_that_ends_before_it_starts() {
    assertRejected(
        () -> serviceThatCannotCompute().validate(gbm(date(CUT + 1), date(CUT), HORIZON)), "from");
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 61})
  void rejects_a_horizon_outside_1_to_60(int horizon) {
    assertRejected(
        () -> serviceThatCannotCompute().validate(gbm(date(100), date(CUT), horizon)),
        "horizon",
        "plazo",
        String.valueOf(Forecaster.MAX_HORIZON));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 60})
  void accepts_the_horizon_limits(int horizon) {
    RangeValidationReport report = service.validate(gbm(date(100), date(100), horizon));

    assertThat(report.plan().horizon()).isEqualTo(horizon);
    assertThat(report.validation().outcomes())
        .singleElement()
        .extracting(RangeOutcome::expiryDate)
        .isEqualTo(date(100 + horizon));
  }

  @ParameterizedTest
  @CsvSource({
    "0, 90, inner",
    "50, 100, outer",
    "90, 50, inner",
    "50, 50, inner",
  })
  void rejects_invalid_intervals(int inner, int outer, String parameter) {
    RangeValidationQuery query =
        new RangeValidationQuery(
            simulation.id(),
            0,
            date(100),
            date(CUT),
            ForecastMethod.GBM.id(),
            HORIZON,
            inner,
            outer);

    assertRejected(() -> serviceThatCannotCompute().validate(query), parameter);
  }

  @Test
  void accepts_the_interval_limits() {
    RangeValidationQuery query =
        new RangeValidationQuery(
            simulation.id(), 0, date(CUT), date(CUT), ForecastMethod.GBM.id(), HORIZON, 1, 99);

    assertThat(service.validate(query).validation().intervals())
        .isEqualTo(new RangeIntervals(1, 99));
  }

  @Test
  void rejects_an_unknown_model() {
    RangeValidationQuery query =
        new RangeValidationQuery(
            simulation.id(), 0, date(CUT), date(CUT), "heston", HORIZON, INNER, OUTER);

    assertThatThrownBy(() -> serviceThatCannotCompute().validate(query))
        .isInstanceOf(UnknownPriceModelException.class);
  }

  @Test
  void unknown_simulation() {
    RangeValidationQuery query = query(UNKNOWN, date(CUT), date(CUT), ForecastMethod.GBM, HORIZON);

    assertThatThrownBy(() -> serviceThatCannotCompute().validate(query))
        .isInstanceOf(SimulationNotFoundException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 2})
  void unknown_path(int pathIndex) {
    RangeValidationQuery query =
        new RangeValidationQuery(
            simulation.id(),
            pathIndex,
            date(CUT),
            date(CUT),
            ForecastMethod.GBM.id(),
            HORIZON,
            INNER,
            OUTER);

    assertThatThrownBy(() -> serviceThatCannotCompute().validate(query))
        .isInstanceOf(ScenarioNotFoundException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"weekend", "before-first", "after-last"})
  void explains_a_period_without_sessions(String kind) {
    LocalDate from =
        switch (kind) {
          case "weekend" -> date(CUT).with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
          case "before-first" -> date(0).minusDays(30);
          default -> date(DAYS - 1).plusDays(1);
        };
    LocalDate to = from.plusDays(1);

    assertRejected(
        () -> serviceThatCannotCompute().validate(gbm(from, to, HORIZON)),
        "from",
        date(0).toString(),
        date(DAYS - 1).toString());
  }

  // Los recuentos, mínimos y plazos elegidos pasan de 31 y no son el año: solo pueden aparecer en
  // el mensaje como cifra propia, nunca como parte de una fecha.
  private void assertNothingEvaluated(RangeValidationQuery query, int... figures) {
    assertThatThrownBy(() -> service.validate(query))
        .isInstanceOfSatisfying(
            InvalidForecastRequestException.class,
            error -> {
              assertThat(error.parameter()).isIn("from", "horizon");
              for (int figure : figures) {
                assertThat(error.getMessage()).containsPattern("\\b" + figure + "\\b");
              }
            });
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void explains_why_nothing_could_be_evaluated_without_history(ForecastMethod method) {
    int days = 40;

    assertNothingEvaluated(
        query(simulation.id(), date(0), date(days - 1), method, HORIZON),
        days,
        method.minimumSessions());
  }

  @Test
  void explains_why_nothing_could_be_evaluated_without_future() {
    int days = 40;
    int horizon = 45;
    RangeValidationQuery query = gbm(date(DAYS - days), date(DAYS - 1), horizon);

    assertNothingEvaluated(query, days, horizon);
    assertThatThrownBy(() -> service.validate(query)).hasMessageContaining("plazo");
  }

  @Test
  void explains_why_nothing_could_be_evaluated_with_both_reasons() {
    SimulationResult asset = imported(simulations, candles(0).subList(0, 100));

    // 59 cortes sin historia y los 41 restantes sin 45 sesiones por delante.
    assertNothingEvaluated(
        query(asset.id(), date(0), date(99), ForecastMethod.GBM, 45), 59, 60, 41, 45);
  }

  @Test
  void explains_why_nothing_could_be_evaluated_when_every_estimation_fails() {
    List<Candle> flat = TestCandles.flat(DAYS, 100.0);
    SimulationResult asset = imported(simulations, flat);
    int first = ForecastMethod.GJR_GARCH_T.minimumSessions() - 1;
    int failed = 37;

    assertNothingEvaluated(
        query(
            asset.id(),
            flat.get(first).date(),
            flat.get(first + failed - 1).date(),
            ForecastMethod.GJR_GARCH_T,
            1),
        failed);
  }

  @Test
  void a_well_specified_model_is_calibrated() {
    SimulationResult series = simulations.simulate(TestSimulations.config(1, 600));
    List<Candle> candles = series.paths().getFirst().candles();
    int cuts = 500;

    RangeSummary total =
        service
            .validate(
                query(
                    series.id(),
                    candles.get(candles.size() - 1 - cuts).date(),
                    candles.get(candles.size() - 2).date(),
                    ForecastMethod.GBM,
                    1))
            .validation()
            .total();

    assertThat(total.cases()).isEqualTo(cuts);
    // Con plazo 1 no hay solapamiento: las desviaciones binomiales son 2,2 y 1,3 puntos y la
    // tolerancia es de unas 4, con margen por el error de estimar la banda.
    assertThat(100.0 * total.insideInner() / cuts).isCloseTo(INNER, within(9.0));
    assertThat(100.0 * (total.insideInner() + total.outerOnly()) / cuts)
        .isCloseTo(OUTER, within(6.0));
  }
}
