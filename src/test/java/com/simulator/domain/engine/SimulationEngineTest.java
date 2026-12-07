package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.support.FixedRandom;
import com.simulator.support.TestSimulations;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationEngineTest {

  @Test
  void rejects_null_calendar() {
    assertThatThrownBy(() ->
            new SimulationEngine(
                null, new BrownianBridgeIntradayGenerator(), SeededRandomProvider::new))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("calendar");
  }

  @Test
  void rejects_null_intraday_generator() {
    assertThatThrownBy(
            () -> new SimulationEngine(TradingCalendar.weekdays(), null, SeededRandomProvider::new))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("intradayGenerator");
  }

  @Test
  void rejects_null_random_factory() {
    assertThatThrownBy(() ->
            new SimulationEngine(
                TradingCalendar.weekdays(), new BrownianBridgeIntradayGenerator(), null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("randomFactory");
  }

  @Test
  void rejects_null_id() {
    assertThatThrownBy(() -> TestSimulations.engine().simulate(null, TestSimulations.config()))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("id");
  }

  @Test
  void rejects_null_config() {
    assertThatThrownBy(() -> TestSimulations.engine().simulate(TestSimulations.ID, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("config");
  }

  @Test
  void produces_the_requested_paths_and_days() {
    SimulationConfig config = TestSimulations.config(3, 5);

    SimulationResult result = TestSimulations.engine().simulate(TestSimulations.ID, config);

    assertThat(result.id()).isEqualTo(TestSimulations.ID);
    assertThat(result.config()).isEqualTo(config);
    assertThat(result.paths()).hasSize(3);
    assertThat(result.paths()).allSatisfy(path -> assertThat(path.candles()).hasSize(5));
    assertThat(result.paths()).extracting(SimulatedPath::index).containsExactly(0, 1, 2);
  }

  @Test
  void advances_only_through_trading_days() {
    SimulationResult result =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(1, 7));

    List<LocalDate> dates = result.paths().getFirst().candles().stream().map(Candle::date).toList();

    assertThat(dates)
        .containsExactly(
            LocalDate.of(2026, 1, 5),
            LocalDate.of(2026, 1, 6),
            LocalDate.of(2026, 1, 7),
            LocalDate.of(2026, 1, 8),
            LocalDate.of(2026, 1, 9),
            LocalDate.of(2026, 1, 12),
            LocalDate.of(2026, 1, 13));
    assertThat(dates)
        .allSatisfy(
            date -> assertThat(date.getDayOfWeek()).isBetween(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
  }

  @Test
  void is_deterministic_for_the_same_seed() {
    SimulationConfig config = TestSimulations.config(2, 10);

    SimulationResult first = TestSimulations.engine().simulate(TestSimulations.ID, config);
    SimulationResult second = TestSimulations.engine().simulate(TestSimulations.ID, config);

    assertThat(first.paths()).isEqualTo(second.paths());
  }

  @Test
  void changes_when_the_seed_changes() {
    SimulationConfig first = TestSimulations.config(1, 5);
    SimulationConfig second =
        new SimulationConfig(
            "ACME",
            first.startDate(),
            first.days(),
            first.paths(),
            first.seed() + 1,
            first.initialPrice(),
            first.annualDrift(),
            first.annualVolatility());

    SimulationResult firstResult = TestSimulations.engine().simulate(TestSimulations.ID, first);
    SimulationResult secondResult = TestSimulations.engine().simulate(TestSimulations.ID, second);

    assertThat(firstResult.paths()).isNotEqualTo(secondResult.paths());
  }

  @Test
  void keeps_ohlc_invariants_and_non_negative_volume() {
    SimulationResult result =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(5, 20));

    assertThat(result.paths())
        .flatExtracting(SimulatedPath::candles)
        .allSatisfy(candle -> {
          assertThat(candle.low()).isLessThanOrEqualTo(Math.min(candle.open(), candle.close()));
          assertThat(candle.high()).isGreaterThanOrEqualTo(Math.max(candle.open(), candle.close()));
          assertThat(candle.volume()).isNotNegative();
        });
  }

  @Test
  void follows_drift_only_when_volatility_is_zero() {
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            seed -> new FixedRandom(0.0));
    double drift = 0.08;
    SimulationConfig config =
        new SimulationConfig("ACME", TestSimulations.START, 3, 1, 0L, 100.0, drift, 0.0);

    List<Candle> candles = engine.simulate(TestSimulations.ID, config).paths().getFirst().candles();

    double expected = 100.0 * Math.exp(drift * 3 / 252);
    assertThat(candles.getLast().close()).isCloseTo(expected, within(1e-9));
  }

  @Test
  void raises_volume_with_the_overnight_gap() {
    double volatility = 0.02;
    long flat = SimulationEngine.volumeFor(0.0, 0.0, 0.0, volatility);
    long gap = SimulationEngine.volumeFor(0.0, 0.03, 0.0, volatility);

    assertThat(gap).isGreaterThan(flat);
  }

  @Test
  void raises_volume_with_the_daily_move() {
    double volatility = 0.02;
    long flat = SimulationEngine.volumeFor(0.0, 0.0, 0.0, volatility);
    long moved = SimulationEngine.volumeFor(0.0, 0.0, 0.03, volatility);

    assertThat(moved).isGreaterThan(flat);
  }

  @Test
  void applies_volume_noise_and_ignores_returns_without_volatility() {
    assertThat(SimulationEngine.volumeFor(0.0, 0.5, -0.4, 0.0))
        .isEqualTo(SimulationEngine.BASE_VOLUME);
    assertThat(SimulationEngine.volumeFor(0.5, 0.5, -0.4, 0.0))
        .isGreaterThan(SimulationEngine.BASE_VOLUME);
  }

  @Test
  void gives_a_gap_day_more_volume_than_a_flat_day() {
    RandomProvider random =
        new RandomProvider() {
          private int calls;

          @Override
          public double nextDouble() {
            return 0.5;
          }

          @Override
          public double nextGaussian() {
            calls++;
            return calls == 5 ? 3.0 : 0.0;
          }
        };
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(), new BrownianBridgeIntradayGenerator(2), seed -> random);
    SimulationConfig config =
        new SimulationConfig("ACME", TestSimulations.START, 2, 1, 0L, 100.0, 0.0, 0.25);

    List<Candle> candles = engine.simulate(TestSimulations.ID, config).paths().getFirst().candles();

    assertThat(candles.get(1).volume()).isGreaterThan(candles.get(0).volume());
  }

  @Test
  void uses_the_seed_plus_the_path_index() {
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            seed -> new FixedRandom(seed));
    SimulationConfig config = TestSimulations.config(2, 1);

    List<Candle> candles =
        engine.simulate(TestSimulations.ID, config).paths().stream()
            .map(path -> path.candles().getFirst())
            .toList();

    assertThat(candles.get(0)).isNotEqualTo(candles.get(1));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2})
  void simulate_path_matches_the_same_path_of_a_full_simulation(int index) {
    SimulationConfig config = TestSimulations.config(3, 30);
    SimulationEngine engine = TestSimulations.engine();

    SimulatedPath single = engine.simulatePath(config, index);

    assertThat(single).isEqualTo(engine.simulate(TestSimulations.ID, config).paths().get(index));
  }

  @Test
  void simulate_path_uses_seed_plus_index() {
    SimulationConfig config = TestSimulations.config(3, 30);
    SimulationConfig shifted =
        singlePathWithSeed(config, SimulationEngine.scenarioSeed(config.seed(), 2));

    SimulatedPath third = TestSimulations.engine().simulatePath(config, 2);
    SimulatedPath first = TestSimulations.engine().simulatePath(shifted, 0);

    assertThat(shifted.seed()).isEqualTo(44L);
    assertThat(third.index()).isEqualTo(2);
    assertThat(third.candles()).isEqualTo(first.candles());
  }

  @ParameterizedTest
  @CsvSource({"42, 0, 42", "42, 2, 44", "0, 5, 5", "-3, 1, -2"})
  void scenario_seed_is_base_seed_plus_index(long seed, int index, long expected) {
    assertThat(SimulationEngine.scenarioSeed(seed, index)).isEqualTo(expected);
  }

  // La semilla publicada solo es útil si regenera el escenario: se comprueba contra simulate.
  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2})
  void simulate_generates_each_path_with_its_scenario_seed(int index) {
    SimulationConfig config = TestSimulations.config(3, 30);
    SimulationConfig single =
        singlePathWithSeed(config, SimulationEngine.scenarioSeed(config.seed(), index));

    List<Candle> fromFull =
        TestSimulations.engine().simulate(TestSimulations.ID, config).paths().get(index).candles();
    List<Candle> fromSeed =
        TestSimulations.engine().simulate(TestSimulations.ID, single).paths().getFirst().candles();

    assertThat(fromSeed).isEqualTo(fromFull);
  }

  private static SimulationConfig singlePathWithSeed(SimulationConfig config, long seed) {
    return new SimulationConfig(
        config.ticker(),
        config.startDate(),
        config.days(),
        1,
        seed,
        config.initialPrice(),
        config.annualDrift(),
        config.annualVolatility());
  }

  @Test
  void simulate_path_is_deterministic() {
    SimulationConfig config = TestSimulations.config(3, 30);

    SimulatedPath first = TestSimulations.engine().simulatePath(config, 1);
    SimulatedPath second = TestSimulations.engine().simulatePath(config, 1);

    assertThat(first).isEqualTo(second);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 3})
  void simulate_path_rejects_index_out_of_range(int index) {
    SimulationConfig config = TestSimulations.config(3, 30);

    assertThatThrownBy(() -> TestSimulations.engine().simulatePath(config, index))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void simulate_path_rejects_null_config() {
    assertThatThrownBy(() -> TestSimulations.engine().simulatePath(null, 0))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("config");
  }

  @Test
  void simulate_path_keeps_ohlc_invariants() {
    List<Candle> candles =
        TestSimulations.engine().simulatePath(TestSimulations.config(3, 30), 1).candles();

    assertThat(candles).hasSize(30);
    for (Candle candle : candles) {
      double bodyLow = Math.min(candle.open(), candle.close());
      double bodyHigh = Math.max(candle.open(), candle.close());
      assertThat(candle.low()).isLessThanOrEqualTo(bodyLow);
      assertThat(bodyLow).isLessThanOrEqualTo(bodyHigh);
      assertThat(bodyHigh).isLessThanOrEqualTo(candle.high());
      assertThat(candle.volume()).isNotNegative();
    }
  }
}
