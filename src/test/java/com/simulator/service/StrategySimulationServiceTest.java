package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.backtest.BacktestMetrics;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.ScenarioBacktest;
import com.simulator.domain.backtest.ScenarioOutcome;
import com.simulator.domain.backtest.StrategySimulationResult;
import com.simulator.domain.backtest.StrategySimulationSummary;
import com.simulator.domain.engine.BrownianBridgeIntradayGenerator;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.domain.statistics.Distribution;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.movingaverage.MovingAverageCrossoverStrategy;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationLimitExceededException;
import com.simulator.service.exceptions.UnknownStrategyException;
import com.simulator.service.indicators.Ta4jMovingAverageCalculator;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.StatefulPriceModel;
import com.simulator.support.TestSimulations;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class StrategySimulationServiceTest {

  private static final int PATHS = 3;
  private static final int DAYS = 60;
  private static final String STRATEGY_ID = "ma-crossover";
  private static final Map<String, String> DEFAULTS = Map.of();
  private static final SimulationConfig CONFIG = TestSimulations.config(PATHS, DAYS);
  private static final BacktestSettings SETTINGS = new BacktestSettings(10_000, 0.1);
  private static final SimulationProperties LIMITS = new SimulationProperties(PATHS, DAYS);

  private final StrategyCatalog catalog =
      new StrategyCatalog(
          List.of(new MovingAverageCrossoverStrategy(new Ta4jMovingAverageCalculator())));
  private final StrategySimulationService service =
      new StrategySimulationService(TestSimulations.engine(), catalog, LIMITS);
  private final SimulationResult reference =
      TestSimulations.engine().simulate(TestSimulations.ID, CONFIG);

  private StrategySimulationResult run(SimulationConfig config, Map<String, String> parameters) {
    return service.run(config, STRATEGY_ID, parameters, SETTINGS);
  }

  private ScenarioBacktest scenario(
      SimulationConfig config, int index, Map<String, String> parameters) {
    return service.scenario(config, index, STRATEGY_ID, parameters, SETTINGS);
  }

  private List<Candle> referenceCandles(int index) {
    return reference.paths().get(index).candles();
  }

  @Test
  void runs_one_backtest_per_scenario_with_seed_plus_index() {
    List<ScenarioOutcome> scenarios = run(CONFIG, DEFAULTS).scenarios();

    assertThat(scenarios).extracting(ScenarioOutcome::index).containsExactly(0, 1, 2);
    assertThat(scenarios)
        .extracting(ScenarioOutcome::seed)
        .containsExactly(TestSimulations.SEED, TestSimulations.SEED + 1, TestSimulations.SEED + 2);
    assertThat(scenarios)
        .extracting(ScenarioOutcome::seed)
        .containsExactlyElementsOf(
            IntStream.range(0, PATHS)
                .mapToObj(i -> SimulationEngine.scenarioSeed(CONFIG.seed(), i))
                .toList());
    assertThat(scenarios)
        .extracting(ScenarioOutcome::finalPrice)
        .containsExactlyElementsOf(
            IntStream.range(0, PATHS)
                .mapToObj(i -> referenceCandles(i).getLast().close())
                .toList());
  }

  @Test
  void scenario_metrics_match_backtest_of_a_stored_simulation() {
    InMemorySimulationRepository repository = new InMemorySimulationRepository();
    SimulationService simulations =
        new SimulationService(
            TestSimulations.engine(), repository, () -> TestSimulations.ID, LIMITS);
    simulations.simulate(CONFIG);
    BacktestService backtests = new BacktestService(simulations, catalog);

    List<ScenarioOutcome> scenarios = run(CONFIG, DEFAULTS).scenarios();

    for (int i = 0; i < PATHS; i++) {
      assertThat(scenarios.get(i).metrics())
          .as("scenario %d", i)
          .isEqualTo(
              backtests.run(TestSimulations.ID, i, STRATEGY_ID, DEFAULTS, SETTINGS).metrics());
    }
  }

  @Test
  void summary_is_computed_from_scenario_metrics() {
    StrategySimulationResult result = run(CONFIG, DEFAULTS);
    List<BacktestMetrics> metrics =
        result.scenarios().stream().map(ScenarioOutcome::metrics).toList();

    // StrategySimulationSummary no define equals: se compara campo a campo, sin tolerancia.
    assertThat(result.summary())
        .usingRecursiveComparison()
        .isEqualTo(StrategySimulationSummary.of(metrics));
    assertThat(result.summary().scenarioCount()).isEqualTo(PATHS);
  }

  @Test
  void same_inputs_give_identical_results() {
    StrategySimulationResult first = run(CONFIG, DEFAULTS);
    StrategySimulationResult second = run(CONFIG, DEFAULTS);

    assertThat(second.scenarios()).isEqualTo(first.scenarios());
    assertThat(second).usingRecursiveComparison().isEqualTo(first);
  }

  @Test
  void contributions_are_deterministic() {
    BacktestSettings withContributions = new BacktestSettings(10_000, 0.1, 500);

    StrategySimulationResult first = service.run(CONFIG, STRATEGY_ID, DEFAULTS, withContributions);
    StrategySimulationResult second = service.run(CONFIG, STRATEGY_ID, DEFAULTS, withContributions);

    assertThat(second).usingRecursiveComparison().isEqualTo(first);
    assertThat(service.scenario(CONFIG, 0, STRATEGY_ID, DEFAULTS, withContributions))
        .isEqualTo(service.scenario(CONFIG, 0, STRATEGY_ID, DEFAULTS, withContributions));
  }

  @Test
  void without_contributions_the_dca_summary_matches_buy_and_hold() {
    StrategySimulationSummary summary = run(CONFIG, DEFAULTS).summary();

    assertThat(summary.dcaReturn()).isEqualTo(summary.buyAndHoldReturn());
    assertThat(summary.contributedCapital())
        .isEqualTo(new Distribution(10_000.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0));
  }

  @Test
  void scenario_returns_candles_and_backtest_of_that_scenario() {
    SimulationService simulations =
        new SimulationService(
            TestSimulations.engine(),
            new InMemorySimulationRepository(),
            () -> TestSimulations.ID,
            LIMITS);
    simulations.simulate(CONFIG);
    BacktestService backtests = new BacktestService(simulations, catalog);

    ScenarioBacktest detail = scenario(CONFIG, 1, DEFAULTS);

    assertThat(detail.index()).isEqualTo(1);
    assertThat(detail.seed()).isEqualTo(TestSimulations.SEED + 1);
    assertThat(detail.seed()).isEqualTo(SimulationEngine.scenarioSeed(CONFIG.seed(), 1));
    assertThat(detail.candles()).isEqualTo(referenceCandles(1));
    assertThat(detail.backtest().metrics())
        .isEqualTo(run(CONFIG, DEFAULTS).scenarios().get(1).metrics());
    assertThat(detail.backtest())
        .isEqualTo(backtests.run(TestSimulations.ID, 1, STRATEGY_ID, DEFAULTS, SETTINGS));
    assertThat(detail.backtest().indicators())
        .hasSize(2)
        .allSatisfy(line -> assertThat(line.values()).hasSize(DAYS))
        .extracting(IndicatorLine::label)
        .containsExactly("SMA 7", "SMA 21");
  }

  // CA-4: con un modelo con estado, regenerar un escenario a demanda da el mismo que el lote.
  @Test
  void regenerated_scenario_matches_the_batch_with_a_stateful_model() {
    int scenarios = 4;
    StatefulPriceModel model = new StatefulPriceModel();
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            SeededRandomProvider::new,
            new PriceModels(List.of(model)));
    StrategySimulationService stateful =
        new StrategySimulationService(engine, catalog, new SimulationProperties(scenarios, 30));
    SimulationConfig config =
        new SimulationConfig(
            "ACME",
            TestSimulations.START,
            30,
            scenarios,
            TestSimulations.SEED,
            100.0,
            model.defaultSettings());
    SimulationResult batch = engine.simulate(TestSimulations.ID, config);
    List<ScenarioOutcome> outcomes =
        stateful.run(config, STRATEGY_ID, DEFAULTS, SETTINGS).scenarios();

    for (int i = 0; i < scenarios; i++) {
      List<Candle> batchCandles = batch.paths().get(i).candles();
      assertThat(stateful.scenario(config, i, STRATEGY_ID, DEFAULTS, SETTINGS).candles())
          .as("scenario %d", i)
          .isEqualTo(batchCandles);
      assertThat(outcomes.get(i).finalPrice())
          .as("final price of scenario %d", i)
          .isEqualTo(batchCandles.getLast().close());
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, PATHS})
  void scenario_outside_range_is_not_found(int index) {
    assertThatThrownBy(() -> scenario(CONFIG, index, DEFAULTS))
        .isInstanceOf(ScenarioNotFoundException.class);
  }

  static Stream<Arguments> invalidParameters() {
    return Stream.of(
        Arguments.of(Map.of("shortWindow", "21", "longWindow", "21"), "shortWindow"),
        Arguments.of(Map.of("longWindow", String.valueOf(DAYS)), "longWindow"));
  }

  @ParameterizedTest
  @MethodSource("invalidParameters")
  void rejects_invalid_strategy_parameters_in_run_and_scenario(
      Map<String, String> parameters, String invalidParameter) {
    Consumer<InvalidStrategyParameterException> parameterIs =
        e -> assertThat(e.parameter()).isEqualTo(invalidParameter);

    assertThatThrownBy(() -> run(CONFIG, parameters))
        .isInstanceOfSatisfying(InvalidStrategyParameterException.class, parameterIs);
    assertThatThrownBy(() -> scenario(CONFIG, 0, parameters))
        .isInstanceOfSatisfying(InvalidStrategyParameterException.class, parameterIs);
  }

  @Test
  void unknown_strategy_throws() {
    assertThatThrownBy(() -> service.run(CONFIG, "foo", DEFAULTS, SETTINGS))
        .isInstanceOf(UnknownStrategyException.class)
        .hasMessage("No existe la estrategia «foo»");
    assertThatThrownBy(() -> service.scenario(CONFIG, 0, "foo", DEFAULTS, SETTINGS))
        .isInstanceOf(UnknownStrategyException.class)
        .hasMessage("No existe la estrategia «foo»");
  }

  static Stream<Arguments> overLimit() {
    return Stream.of(
        Arguments.of(TestSimulations.config(PATHS + 1, DAYS), "paths must be <= 3"),
        Arguments.of(TestSimulations.config(PATHS, DAYS + 1), "days must be <= 60"));
  }

  @ParameterizedTest
  @MethodSource("overLimit")
  void rejects_paths_or_days_over_limit(SimulationConfig config, String message) {
    assertThatThrownBy(() -> run(config, DEFAULTS))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage(message);
    assertThatThrownBy(() -> scenario(config, 0, DEFAULTS))
        .isInstanceOf(SimulationLimitExceededException.class)
        .hasMessage(message);
  }

  // CA-15: el caso de uso no puede guardar nada porque no recibe ningún medio para hacerlo.
  @Test
  void does_not_depend_on_any_persistence() {
    List<Class<?>> forbidden = List.of(SimulationRepository.class, SimulationService.class);

    assertThat(StrategySimulationService.class.getConstructors())
        .allSatisfy(constructor ->
            assertThat(constructor.getParameterTypes())
                .noneMatch(type -> forbidden.stream().anyMatch(f -> f.isAssignableFrom(type))));
    assertThat(
            Arrays.stream(StrategySimulationService.class.getDeclaredFields()).map(Field::getType))
        .noneMatch(type -> forbidden.stream().anyMatch(f -> f.isAssignableFrom(type)));
  }
}
