package com.simulator.domain.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.engine.GjrGarchProcess;
import com.simulator.domain.engine.PriceProcess;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.support.RecordingPriceModel;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ForecastFanTest {

  private static final double LAST_CLOSE = 100.0;
  private static final int PATHS = 1_000;
  private static final long SEED = 42L;
  private static final double DRIFT = 0.08;
  private static final double VOLATILITY = 0.25;
  private static final double ROUNDING = 1e-12;
  private static final Supplier<PriceProcess> BROWNIAN =
      () -> new GeometricBrownianMotion(DRIFT, VOLATILITY);

  private static List<LocalDate> sessions(int count) {
    return IntStream.range(0, count).mapToObj(i -> LocalDate.of(2026, 1, 5).plusDays(i)).toList();
  }

  private static List<ForecastStep> project(
      int horizon, long seed, Supplier<PriceProcess> startPath) {
    return ForecastFan.project(
        LAST_CLOSE, sessions(horizon), PATHS, seed, SeededRandomProvider::new, startPath);
  }

  private static double[] percentiles(PercentileBand band) {
    return new double[] {band.p5(), band.p25(), band.p50(), band.p75(), band.p95()};
  }

  private static void assertFlat(PercentileBand band, double expected) {
    for (double percentile : percentiles(band)) {
      assertThat(percentile).isCloseTo(expected, within(ROUNDING));
    }
  }

  @Test
  void one_step_per_session() {
    List<ForecastStep> steps = project(20, SEED, BROWNIAN);

    assertThat(steps).extracting(ForecastStep::date).containsExactlyElementsOf(sessions(20));
  }

  // Tolerancias en unidades de σ√(h/252): unos 4 errores estándar del cuantil con n = 1.000
  // (0,067 en p5/p95, 0,043 en p25/p75 y 0,040 en p50).
  @ParameterizedTest
  @ValueSource(ints = {1, 20, 60})
  void brownian_percentiles_match_the_lognormal(int horizon) {
    PercentileBand price = project(60, SEED, BROWNIAN).get(horizon - 1).price();

    double years = horizon / 252.0;
    double mean = (DRIFT - 0.5 * VOLATILITY * VOLATILITY) * years;
    double deviation = VOLATILITY * Math.sqrt(years);
    double[] z = {-1.6449, -0.6745, 0.0, 0.6745, 1.6449};
    double[] tolerance = {0.27, 0.18, 0.18, 0.18, 0.27};
    double[] actual = percentiles(price);
    for (int i = 0; i < z.length; i++) {
      assertThat(Math.log(actual[i] / LAST_CLOSE))
          .as("percentile %d at session %d", i, horizon)
          .isCloseTo(mean + z[i] * deviation, within(tolerance[i] * deviation));
    }
  }

  @Test
  void brownian_volatility_is_flat() {
    List<ForecastStep> steps = project(20, SEED, BROWNIAN);

    assertThat(steps)
        .hasSize(20)
        .allSatisfy(step -> assertFlat(step.annualizedVolatility(), VOLATILITY));
  }

  @Test
  void first_garch_volatility_is_known() {
    GjrGarchParameters parameters = new GjrGarchParameters(DRIFT, VOLATILITY, 0.05, 0.85, 0.10, 6);

    List<ForecastStep> steps = project(20, SEED, () -> new GjrGarchProcess(parameters));

    assertFlat(steps.get(0).annualizedVolatility(), VOLATILITY);
    PercentileBand last = steps.get(19).annualizedVolatility();
    assertThat(last.p95()).isGreaterThan(last.p5());
  }

  @Test
  void reads_volatility_before_each_session_return() {
    RecordingPriceModel model = new RecordingPriceModel();
    PriceProcess process = model.startPath(null);

    ForecastFan.project(LAST_CLOSE, sessions(2), 1, SEED, SeededRandomProvider::new, () -> process);

    List<String> session =
        List.of(
            RecordingPriceModel.DAILY_LOG_VOLATILITY,
            RecordingPriceModel.logReturn(1.0),
            RecordingPriceModel.END_SESSION);
    assertThat(model.calls())
        .containsExactlyElementsOf(
            Collections.nCopies(2, session).stream().flatMap(List::stream).toList());
  }

  @Test
  void without_volatility_all_paths_agree() {
    List<ForecastStep> steps = project(20, SEED, () -> new GeometricBrownianMotion(0.0, 0.0));

    assertThat(steps).hasSize(20).allSatisfy(step -> assertFlat(step.price(), LAST_CLOSE));
  }

  @Test
  void a_shorter_horizon_is_a_prefix() {
    assertThat(project(20, SEED, BROWNIAN).subList(0, 10)).isEqualTo(project(10, SEED, BROWNIAN));
  }

  @Test
  void same_seed_same_fan() {
    assertThat(project(20, SEED, BROWNIAN)).isEqualTo(project(20, SEED, BROWNIAN));
  }

  // Semilla lejana: 43 compartiría 999 de las 1.000 semillas de camino con 42.
  @Test
  void another_seed_changes_the_fan() {
    assertThat(project(20, SEED, BROWNIAN)).isNotEqualTo(project(20, 10_042L, BROWNIAN));
  }

  @Test
  void each_path_gets_its_own_process_and_seed() {
    AtomicInteger processes = new AtomicInteger();
    List<Long> seeds = new ArrayList<>();

    ForecastFan.project(
        LAST_CLOSE,
        sessions(3),
        PATHS,
        SEED,
        seed -> {
          seeds.add(seed);
          return new SeededRandomProvider(seed);
        },
        () -> {
          processes.incrementAndGet();
          return BROWNIAN.get();
        });

    assertThat(processes).hasValue(PATHS);
    assertThat(seeds)
        .containsExactlyInAnyOrderElementsOf(LongStream.range(SEED, SEED + PATHS).boxed().toList());
  }

  @ParameterizedTest
  @CsvSource({
    "0.0, 5, 1000",
    "-1.0, 5, 1000",
    "NaN, 5, 1000",
    "Infinity, 5, 1000",
    "100.0, 0, 1000",
    "100.0, 5, 0"
  })
  void rejects_invalid_arguments(double lastClose, int horizon, int paths) {
    assertThatThrownBy(() ->
            ForecastFan.project(
                lastClose, sessions(horizon), paths, SEED, SeededRandomProvider::new, BROWNIAN))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            ForecastFan.finalPrices(
                lastClose, sessions(horizon), paths, SEED, SeededRandomProvider::new, BROWNIAN))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 20, 60})
  void final_prices_match_the_last_step_of_the_fan(int horizon) {
    double[] prices =
        ForecastFan.finalPrices(
            LAST_CLOSE, sessions(horizon), PATHS, SEED, SeededRandomProvider::new, BROWNIAN);

    assertThat(prices).hasSize(PATHS);
    assertThat(PercentileBand.of(prices))
        .isEqualTo(project(horizon, SEED, BROWNIAN).getLast().price());
  }
}
