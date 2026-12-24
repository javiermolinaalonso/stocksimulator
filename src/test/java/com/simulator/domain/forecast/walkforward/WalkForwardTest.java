package com.simulator.domain.forecast.walkforward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.estimation.EstimationFailedException;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.forecast.HorizonForecast;
import com.simulator.domain.forecast.PriceDistribution;
import com.simulator.domain.forecast.PriceInterval;
import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class WalkForwardTest {

  private static final List<Candle> CANDLES = TestCandles.simulated(1, 100).getFirst();

  // Las semillas no se registran: el motor estima los cortes en paralelo.
  private static final Forecaster FORECASTER =
      new Forecaster(
          TradingCalendar.weekdays(), SeededRandomProvider::new, new GjrGarchEstimator());

  // PriceDistribution no redefine equals: se comparan los intervalos que da.
  private record Band(PriceInterval inner, PriceInterval outer) {
    static Band of(PriceDistribution distribution) {
      return new Band(distribution.interval(50), distribution.interval(90));
    }

    static Band at(HorizonForecast forecast) {
      return of(forecast.distribution());
    }
  }

  private static <R> WalkForwardRun<R> run(
      List<Candle> candles, WalkForwardPlan plan, Function<HorizonForecast, R> evaluator) {
    return new WalkForward(FORECASTER).run(TestSimulations.ID, candles, plan, evaluator);
  }

  private static WalkForwardRun<LocalDate> cutDates(List<Candle> candles, WalkForwardPlan plan) {
    return run(candles, plan, forecast -> forecast.cut().date());
  }

  private static WalkForwardPlan plan(
      List<Candle> candles, int first, int last, ForecastMethod method, int horizon) {
    return new WalkForwardPlan(
        candles.get(first).date(), candles.get(last).date(), method, horizon);
  }

  private static WalkForwardPlan gbm(List<Candle> candles, int first, int last, int horizon) {
    return plan(candles, first, last, ForecastMethod.GBM, horizon);
  }

  private static List<LocalDate> dates(List<Candle> candles, int first, int last) {
    return candles.subList(first, last + 1).stream().map(Candle::date).toList();
  }

  @Test
  void evaluates_every_session_of_the_period_in_order() {
    WalkForwardRun<LocalDate> run = cutDates(CANDLES, gbm(CANDLES, 70, 79, 5));

    assertThat(run.results()).containsExactlyElementsOf(dates(CANDLES, 70, 79));
    assertThat(run.exclusions()).isEqualTo(new Exclusions(0, 0, 0));
    assertThat(run.exclusions().total()).isZero();
  }

  @ParameterizedTest
  @CsvSource({"GBM, 100, 70, 72", "GJR_GARCH_T, 260, 252, 253"})
  void each_cut_only_sees_its_past(ForecastMethod method, int sessions, int first, int last) {
    List<Candle> candles =
        TestCandles.simulated(1, sessions, TestSimulations.gjr(Map.of())).getFirst();
    int horizon = 5;

    List<HorizonForecast> results =
        run(candles, plan(candles, first, last, method, horizon), Function.identity()).results();

    assertThat(results).hasSize(last - first + 1);
    for (int i = first; i <= last; i++) {
      HorizonForecast result = results.get(i - first);
      List<Candle> past = candles.subList(0, i + 1);
      assertThat(result.history()).containsExactlyElementsOf(past);
      assertThat(result.future())
          .containsExactlyElementsOf(candles.subList(i + 1, i + 1 + horizon));
      assertThat(Band.at(result))
          .isEqualTo(Band.of(FORECASTER.distributionAt(TestSimulations.ID, past, method, horizon)));
    }
  }

  private static Candle tripled(Candle candle) {
    return new Candle(
        candle.date(),
        3 * candle.open(),
        3 * candle.high(),
        3 * candle.low(),
        3 * candle.close(),
        candle.volume());
  }

  @Test
  void changing_the_future_does_not_change_the_distribution() {
    int last = 79;
    List<Candle> changed =
        IntStream.range(0, CANDLES.size())
            .mapToObj(i -> i > last ? tripled(CANDLES.get(i)) : CANDLES.get(i))
            .toList();
    WalkForwardPlan plan = gbm(CANDLES, 70, last, 5);

    List<Band> original = run(CANDLES, plan, Band::at).results();
    List<Band> withAnotherFuture = run(changed, plan, Band::at).results();

    assertThat(original).hasSize(10);
    assertThat(withAnotherFuture).isEqualTo(original);
  }

  @Test
  void counts_cuts_without_enough_history() {
    WalkForwardRun<LocalDate> run = cutDates(CANDLES, gbm(CANDLES, 49, 69, 5));

    // El índice 59 es el primer corte con 60 velas.
    assertThat(run.results()).containsExactlyElementsOf(dates(CANDLES, 59, 69));
    assertThat(run.exclusions()).isEqualTo(new Exclusions(10, 0, 0));
  }

  @Test
  void counts_cuts_without_enough_future() {
    WalkForwardRun<LocalDate> run = cutDates(CANDLES, gbm(CANDLES, 80, 99, 14));

    // El índice 85 tiene exactamente 14 velas detrás.
    assertThat(run.results()).containsExactlyElementsOf(dates(CANDLES, 80, 85));
    assertThat(run.exclusions()).isEqualTo(new Exclusions(0, 14, 0));
  }

  @Test
  void a_cut_without_history_nor_future_is_counted_once() {
    List<Candle> candles = CANDLES.subList(0, 50);

    WalkForwardRun<LocalDate> run = cutDates(candles, gbm(candles, 40, 49, 5));

    assertThat(run.results()).isEmpty();
    assertThat(run.exclusions()).isEqualTo(new Exclusions(10, 0, 0));
    assertThat(run.exclusions().total()).isEqualTo(10);
  }

  @Test
  void counts_failed_estimations_and_goes_on() {
    List<Candle> flat = TestCandles.flat(260, 100.0);

    WalkForwardRun<LocalDate> run =
        cutDates(flat, plan(flat, 0, 259, ForecastMethod.GJR_GARCH_T, 5));

    assertThat(run.results()).isEmpty();
    assertThat(run.exclusions()).isEqualTo(new Exclusions(251, 5, 4));
    assertThat(run.exclusions().total()).isEqualTo(260);
  }

  // 252 cierres iguales y después los de un camino simulado.
  private static List<Candle> flatThenMoving() {
    return TestCandles.closingAt(
        DoubleStream.concat(
                DoubleStream.generate(() -> 100.0).limit(252),
                CANDLES.stream().limit(8).mapToDouble(Candle::close))
            .toArray());
  }

  @Test
  void a_failed_estimation_does_not_exclude_the_other_cuts() {
    List<Candle> candles = flatThenMoving();
    List<LocalDate> converged = new ArrayList<>();
    int failed = 0;
    for (int i = 251; i <= 253; i++) {
      try {
        FORECASTER.distributionAt(
            TestSimulations.ID, candles.subList(0, i + 1), ForecastMethod.GJR_GARCH_T, 5);
        converged.add(candles.get(i).date());
      } catch (EstimationFailedException e) {
        failed++;
      }
    }
    assertThat(failed).isPositive();
    assertThat(converged).isNotEmpty();

    WalkForwardRun<LocalDate> run =
        cutDates(candles, plan(candles, 251, 253, ForecastMethod.GJR_GARCH_T, 5));

    assertThat(run.results()).containsExactlyElementsOf(converged);
    assertThat(run.exclusions()).isEqualTo(new Exclusions(0, 0, failed));
  }

  static Stream<RuntimeException> evaluatorErrors() {
    return Stream.of(new IllegalStateException("boom"), new EstimationFailedException());
  }

  @ParameterizedTest
  @MethodSource("evaluatorErrors")
  void an_error_of_the_evaluator_is_not_an_exclusion(RuntimeException error) {
    WalkForwardPlan plan = gbm(CANDLES, 70, 79, 5);

    assertThatThrownBy(() ->
            run(
                CANDLES,
                plan,
                forecast -> {
                  throw error;
                }))
        .isInstanceOf(error.getClass());
  }

  private static LocalDate saturdayAfterCandle70() {
    return CANDLES.get(70).date().with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
  }

  @Test
  void period_limits_may_not_be_sessions() {
    LocalDate saturday = saturdayAfterCandle70();

    WalkForwardRun<LocalDate> run =
        cutDates(
            CANDLES, new WalkForwardPlan(saturday, saturday.plusDays(8), ForecastMethod.GBM, 5));

    // De lunes a viernes de la semana que hay dentro.
    assertThat(run.results())
        .containsExactlyElementsOf(
            IntStream.rangeClosed(2, 6).mapToObj(saturday::plusDays).toList());
    assertThat(run.exclusions()).isEqualTo(new Exclusions(0, 0, 0));
  }

  @Test
  void a_period_without_sessions_gives_nothing() {
    LocalDate saturday = saturdayAfterCandle70();

    WalkForwardRun<LocalDate> run =
        cutDates(
            CANDLES, new WalkForwardPlan(saturday, saturday.plusDays(1), ForecastMethod.GBM, 5));

    assertThat(run.results()).isEmpty();
    assertThat(run.exclusions()).isEqualTo(new Exclusions(0, 0, 0));
  }

  @Test
  void same_run_same_result() {
    WalkForwardPlan plan = gbm(CANDLES, 59, 98, 1);

    List<Band> first = run(CANDLES, plan, Band::at).results();
    List<Band> second = run(CANDLES, plan, Band::at).results();

    assertThat(first).hasSize(40);
    assertThat(second).isEqualTo(first);
  }
}
