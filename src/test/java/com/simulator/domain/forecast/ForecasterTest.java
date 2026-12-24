package com.simulator.domain.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.estimation.EstimationFailedException;
import com.simulator.domain.estimation.GjrGarchEstimate;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.LogReturns;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ForecasterTest {

  private static final UUID ID = TestSimulations.ID;
  private static final double RELATIVE = 1e-9;
  private static final double ROUNDING = 1e-12;
  private static final double PRICE = 100.0;
  private static final double TRADING_DAYS = GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
  private static final List<Candle> HISTORY =
      TestCandles.simulated(1, 300, TestSimulations.gjr(Map.of())).getFirst();

  private static final Forecaster FORECASTER = forecaster(new ArrayList<>());

  private static Forecaster forecaster(List<Long> seeds) {
    return new Forecaster(
        TradingCalendar.weekdays(),
        seed -> {
          seeds.add(seed);
          return new SeededRandomProvider(seed);
        },
        new GjrGarchEstimator());
  }

  private static Forecast forecast(List<Candle> history, ForecastMethod method, int horizon) {
    return FORECASTER.forecast(ID, history, method, horizon);
  }

  private static List<Candle> first(int sessions) {
    return HISTORY.subList(0, sessions);
  }

  private static double[] percentiles(PercentileBand band) {
    return new double[] {band.p5(), band.p25(), band.p50(), band.p75(), band.p95()};
  }

  private static void assertFlat(PercentileBand band, double expected, double tolerance) {
    for (double percentile : percentiles(band)) {
      assertThat(percentile).isCloseTo(expected, within(tolerance));
    }
  }

  // 60 rendimientos, mitad +0,02 y mitad −0,01: media 0,005 y desviaciones de ±0,015.
  private static List<Candle> alternatingReturns() {
    double[] closes = new double[61];
    closes[0] = PRICE;
    for (int i = 1; i < closes.length; i++) {
      closes[i] = closes[i - 1] * Math.exp(i % 2 == 1 ? 0.02 : -0.01);
    }
    return TestCandles.closingAt(closes);
  }

  @Test
  void brownian_fit_uses_the_mean_and_deviation_of_the_returns() {
    List<Candle> history = alternatingReturns();
    double volatility = Math.sqrt(TRADING_DAYS * 60 * 0.015 * 0.015 / 59);
    double drift = TRADING_DAYS * 0.005 + volatility * volatility / 2;

    Forecast forecast = forecast(history, ForecastMethod.GBM, 20);

    assertThat(forecast.method()).isEqualTo(ForecastMethod.GBM);
    assertThat(forecast.fit())
        .isInstanceOfSatisfying(
            ForecastFit.Brownian.class,
            fit -> {
              assertThat(fit.process().annualVolatility())
                  .isCloseTo(volatility, within(RELATIVE * volatility));
              assertThat(fit.process().annualDrift()).isCloseTo(drift, within(RELATIVE * drift));
            });
    assertThat(forecast.steps())
        .hasSize(20)
        .allSatisfy(
            step -> assertFlat(step.annualizedVolatility(), volatility, RELATIVE * volatility));
    // La mediana crece 0,005 por sesión; 0,18σ√h son unos 4 errores estándar con 1.000 caminos.
    double deviation = volatility * Math.sqrt(20 / TRADING_DAYS);
    assertThat(Math.log(forecast.steps().getLast().price().p50() / forecast.lastClose()))
        .isCloseTo(20 * 0.005, within(0.18 * deviation));
  }

  @Test
  void garch_fit_is_the_estimate_of_the_history() {
    GjrGarchEstimate expected = new GjrGarchEstimator().estimate(LogReturns.of(HISTORY));
    double volatility = Math.sqrt(TRADING_DAYS * expected.nextDailyVariance());

    Forecast forecast = forecast(HISTORY, ForecastMethod.GJR_GARCH_T, 20);

    assertThat(forecast.method()).isEqualTo(ForecastMethod.GJR_GARCH_T);
    assertThat(forecast.fit()).isEqualTo(new ForecastFit.GjrGarch(expected));
    // Sin esta separación, arrancar en la varianza de largo plazo también pasaría.
    assertThat(volatility)
        .isNotCloseTo(expected.parameters().longRunVolatility(), within(1e-3 * volatility));
    assertFlat(
        forecast.steps().getFirst().annualizedVolatility(), volatility, ROUNDING * volatility);
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void forecast_starts_after_the_cut(ForecastMethod method) {
    int sessions =
        IntStream.rangeClosed(method.minimumSessions(), HISTORY.size())
            .filter(n -> HISTORY.get(n - 1).date().getDayOfWeek() == DayOfWeek.FRIDAY)
            .findFirst()
            .orElseThrow();
    List<Candle> history = first(sessions);
    Candle cut = history.getLast();

    Forecast forecast = forecast(history, method, 20);

    assertThat(forecast.session()).isEqualTo(cut.date());
    assertThat(forecast.lastClose()).isEqualTo(cut.close());
    // Cuatro semanas completas de lunes a viernes a partir del lunes siguiente.
    List<LocalDate> expected =
        Stream.iterate(cut.date().plusDays(3), date -> date.plusDays(1))
            .filter(TradingCalendar.weekdays()::isTradingDay)
            .limit(20)
            .toList();
    assertThat(forecast.steps()).extracting(ForecastStep::date).containsExactlyElementsOf(expected);
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void same_input_same_forecast(ForecastMethod method) {
    Forecast first = forecast(HISTORY, method, 20);

    Forecast second = forecaster(new ArrayList<>()).forecast(ID, HISTORY, method, 20);

    assertThat(second).isEqualTo(first);
  }

  private static long firstSeed(UUID id, List<Candle> history, ForecastMethod method, int horizon) {
    List<Long> seeds = new ArrayList<>();
    forecaster(seeds).forecast(id, history, method, horizon);
    assertThat(seeds).hasSize(Forecaster.PATHS);
    return seeds.getFirst();
  }

  @Test
  void the_seed_depends_on_asset_cut_and_model() {
    long seed = firstSeed(ID, HISTORY, ForecastMethod.GBM, 20);
    List<Candle> otherPath = TestCandles.simulated(2, 300).getLast();

    assertThat(Forecaster.PATHS).isEqualTo(1_000);
    assertThat(
            List.of(
                firstSeed(new UUID(0, 2), HISTORY, ForecastMethod.GBM, 20),
                firstSeed(new UUID(1, 1), HISTORY, ForecastMethod.GBM, 20),
                firstSeed(ID, first(299), ForecastMethod.GBM, 20),
                firstSeed(ID, HISTORY, ForecastMethod.GJR_GARCH_T, 20)))
        .doesNotContain(seed)
        .doesNotHaveDuplicates();
    assertThat(firstSeed(ID, HISTORY, ForecastMethod.GBM, 5)).isEqualTo(seed);
    // Misma acción y mismo corte en otra trayectoria: la semilla no depende de los precios.
    assertThat(otherPath.getLast().date()).isEqualTo(HISTORY.getLast().date());
    assertThat(firstSeed(ID, otherPath, ForecastMethod.GBM, 20)).isEqualTo(seed);
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void a_shorter_horizon_is_a_prefix(ForecastMethod method) {
    assertThat(forecast(HISTORY, method, 5).steps())
        .isEqualTo(forecast(HISTORY, method, 20).steps().subList(0, 5));
  }

  @ParameterizedTest
  @CsvSource({"GBM, 60", "GJR_GARCH_T, 252"})
  void accepts_the_minimum_history_and_rejects_less(ForecastMethod method, int minimum) {
    assertThat(forecast(first(minimum), method, 20).steps()).hasSize(20);
    assertThatIllegalArgumentException().isThrownBy(() -> forecast(first(minimum - 1), method, 20));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 60})
  void accepts_the_horizon_limits(int horizon) {
    assertThat(Forecaster.MAX_HORIZON).isEqualTo(60);
    assertThat(Forecaster.DEFAULT_HORIZON).isEqualTo(20);
    assertThat(forecast(HISTORY, ForecastMethod.GBM, horizon).steps()).hasSize(horizon);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 61})
  void rejects_a_horizon_outside_1_to_60(int horizon) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> forecast(HISTORY, ForecastMethod.GBM, horizon));
  }

  @Test
  void flat_prices_give_a_collapsed_brownian_fan() {
    Forecast forecast = forecast(TestCandles.flat(60, PRICE), ForecastMethod.GBM, 20);

    assertThat(forecast.steps())
        .hasSize(20)
        .allSatisfy(step -> {
          assertFlat(step.price(), PRICE, ROUNDING);
          assertFlat(step.annualizedVolatility(), 0, ROUNDING);
        });
    assertThatThrownBy(() -> forecast(TestCandles.flat(252, PRICE), ForecastMethod.GJR_GARCH_T, 20))
        .isInstanceOf(EstimationFailedException.class);
  }

  private static PriceDistribution distribution(
      List<Candle> history, ForecastMethod method, int horizon) {
    return FORECASTER.distributionAt(ID, history, method, horizon);
  }

  // Sin tolerancia: la validación de rangos debe usar bit a bit la banda de Forecasting.
  @ParameterizedTest
  @CsvSource({
    "GBM, 1",
    "GBM, 14",
    "GBM, 60",
    "GJR_GARCH_T, 1",
    "GJR_GARCH_T, 14",
    "GJR_GARCH_T, 60"
  })
  void distribution_band_is_the_forecast_band(ForecastMethod method, int horizon) {
    PercentileBand band = forecast(HISTORY, method, horizon).steps().getLast().price();

    PriceDistribution distribution = distribution(HISTORY, method, horizon);

    assertThat(distribution.interval(50)).isEqualTo(new PriceInterval(band.p25(), band.p75()));
    assertThat(distribution.interval(90)).isEqualTo(new PriceInterval(band.p5(), band.p95()));
  }

  // Un percentil por camino: recorre los 1.000 precios ordenados.
  private static double[] sortedPrices(PriceDistribution distribution) {
    return IntStream.range(0, Forecaster.PATHS)
        .mapToDouble(i -> distribution.percentile(i / (Forecaster.PATHS - 1.0)))
        .toArray();
  }

  @ParameterizedTest
  @EnumSource(ForecastMethod.class)
  void same_input_same_distribution(ForecastMethod method) {
    PriceDistribution first = distribution(HISTORY, method, 14);

    PriceDistribution second =
        forecaster(new ArrayList<>()).distributionAt(ID, HISTORY, method, 14);

    assertThat(sortedPrices(second)).containsExactly(sortedPrices(first));
  }

  @ParameterizedTest
  @CsvSource({"GBM, 59, 14", "GJR_GARCH_T, 251, 14", "GBM, 300, 0", "GBM, 300, 61"})
  void distribution_applies_the_same_limits(ForecastMethod method, int sessions, int horizon) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> distribution(first(sessions), method, horizon));
  }
}
