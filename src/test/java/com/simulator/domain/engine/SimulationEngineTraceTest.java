package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PathWithVolatility;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.support.TestSimulations;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class SimulationEngineTraceTest {

  private static final SimulationEngine ENGINE = TestSimulations.engine();
  private static final double DAILY_VOLATILITY_25 = 0.25 / Math.sqrt(252);

  private static PriceModelSettings profiledGarch() {
    return PriceModels.standard().settings("gjr-garch-t", Map.of());
  }

  private static Stream<Arguments> models() {
    return Stream.of(
        Arguments.of("garch without profile", TestSimulations.gjr(Map.of())),
        Arguments.of("garch large-cap with regimes", profiledGarch()),
        Arguments.of("gbm", TestSimulations.gbm(0.08, 0.25)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("models")
  void traces_the_same_candles_as_simulate_path(String label, PriceModelSettings model) {
    SimulationConfig config = TestSimulations.config(3, 300, model);

    PathWithVolatility traced = ENGINE.tracePath(config, 2);

    assertThat(traced.path()).isEqualTo(ENGINE.simulatePath(config, 2));
    assertThat(traced.path())
        .isEqualTo(ENGINE.simulate(TestSimulations.ID, config).paths().get(2));
  }

  @Test
  void traces_one_forecast_per_session() {
    SimulationConfig config = TestSimulations.config(2, 40, TestSimulations.gjr(Map.of()));

    PathWithVolatility traced = ENGINE.tracePath(config, 1);

    assertThat(traced.forecastDailyLogVolatilities()).hasSize(40);
    assertThat(traced.path().candles()).hasSize(40);
  }

  @Test
  void gbm_forecast_is_its_constant_daily_volatility() {
    SimulationConfig config = TestSimulations.config(1, 30, TestSimulations.gbm(0.08, 0.25));

    PathWithVolatility traced = ENGINE.tracePath(config, 0);

    assertThat(traced.forecastDailyLogVolatilities())
        .hasSize(30)
        .allSatisfy(value -> assertThat(value).isEqualTo(DAILY_VOLATILITY_25));
  }

  @Test
  void forecast_follows_the_gjr_recursion_of_each_session() {
    SimulationConfig config = TestSimulations.config(1, 250, TestSimulations.gjr(Map.of()));
    double alpha = 0.05;
    double beta = 0.88;
    double gamma = 0.06;
    double drift = 0.08 / 252;
    double longRunVariance = 0.25 * 0.25 / 252;
    double omega = longRunVariance * (1 - alpha - beta - gamma / 2);

    PathWithVolatility traced = ENGINE.tracePath(config, 0);
    List<Candle> candles = traced.path().candles();
    List<Double> forecasts = traced.forecastDailyLogVolatilities();

    double previousVariance = longRunVariance;
    double previousClose = config.initialPrice();
    for (int i = 0; i < candles.size(); i++) {
      double close = candles.get(i).close();
      double shock = Math.log(close / previousClose) - (drift - previousVariance / 2);
      double expected =
          omega + (alpha + (shock < 0 ? gamma : 0.0)) * shock * shock + beta * previousVariance;
      double variance = forecasts.get(i) * forecasts.get(i);
      assertThat(variance).as("session %d", i).isCloseTo(expected, within(expected * 1e-9));
      previousVariance = variance;
      previousClose = close;
    }
  }

  @Test
  void forecast_rises_after_a_large_drop() {
    // Con la semilla 42 se espera alguna sesión con caída mayor que 3 sigmas; si no, usar la
    // primera semilla posterior que la tenga y dejarlo escrito aquí.
    SimulationConfig config =
        new SimulationConfig(
            "ACME",
            TestSimulations.START,
            2000,
            1,
            TestSimulations.SEED,
            100.0,
            TestSimulations.gjr(Map.of()));

    PathWithVolatility traced = ENGINE.tracePath(config, 0);
    List<Candle> candles = traced.path().candles();
    List<Double> forecasts = traced.forecastDailyLogVolatilities();

    List<Integer> drops = new ArrayList<>();
    for (int c = 1; c < candles.size(); c++) {
      double logReturn = Math.log(candles.get(c).close() / candles.get(c - 1).close());
      if (logReturn < -3 * forecasts.get(c - 1)) {
        drops.add(c);
      }
    }

    assertThat(drops).isNotEmpty();
    for (int c : drops) {
      assertThat(forecasts.get(c)).as("session %d", c).isGreaterThan(forecasts.get(c - 1));
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("models")
  void trace_path_is_deterministic(String label, PriceModelSettings model) {
    SimulationConfig config = TestSimulations.config(5, 300, model);

    assertThat(ENGINE.tracePath(config, 3)).isEqualTo(ENGINE.tracePath(config, 3));
    assertThat(ENGINE.tracePath(config, 3))
        .isEqualTo(ENGINE.tracePath(TestSimulations.config(4, 300, model), 3));
  }

  @Test
  void trace_path_rejects_index_out_of_range() {
    SimulationConfig config = TestSimulations.config(2, 5);

    assertThatThrownBy(() -> ENGINE.tracePath(config, -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ENGINE.tracePath(config, 2))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void trace_path_rejects_null_config() {
    assertThatThrownBy(() -> ENGINE.tracePath(null, 0)).isInstanceOf(NullPointerException.class);
  }
}
