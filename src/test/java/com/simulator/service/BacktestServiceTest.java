package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.exceptions.UnknownStrategyException;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestSimulations;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BacktestServiceTest {

  private static final int PATHS = 2;
  private static final int DAYS = 30;
  private static final String WINDOW = "window";
  private static final int DEFAULT_WINDOW = 5;
  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "scripted-window",
          "Scripted with window",
          List.of(new IntegerParameter(WINDOW, "Ventana", DEFAULT_WINDOW, 1, 50)));
  private static final BacktestSettings SETTINGS = new BacktestSettings(10_000.0, 1.0);

  private final SimulationService simulations =
      new SimulationService(
          TestSimulations.engine(),
          new InMemorySimulationRepository(),
          () -> TestSimulations.ID,
          new SimulationProperties(PATHS, DAYS));
  private final SimulationResult simulation =
      simulations.simulate(TestSimulations.config(PATHS, DAYS));
  private final ScriptedStrategy strategy = ScriptedStrategy.of(DESCRIPTOR, script(simulation));
  private final BacktestService service =
      new BacktestService(simulations, new StrategyCatalog(List.of(strategy)));

  // Una compra al principio y una venta al final: el backtest tiene al menos una operación.
  private static String script(SimulationResult simulation) {
    int candles = simulation.paths().getFirst().candles().size();
    return ".B" + ".".repeat(candles - 4) + "S.";
  }

  private BacktestResult run(int pathIndex, Map<String, String> parameters) {
    return service.run(TestSimulations.ID, pathIndex, DESCRIPTOR.id(), parameters, SETTINGS);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1})
  void runs_strategy_on_the_requested_scenario(int pathIndex) {
    List<Candle> candles = simulation.paths().get(pathIndex).candles();

    BacktestResult result = run(pathIndex, Map.of());

    assertThat(strategy.receivedCandles()).isEqualTo(candles);
    assertThat(result.trades()).isNotEmpty();
    assertThat(result)
        .isEqualTo(
            new BacktestEngine()
                .run(
                    candles, strategy, StrategyParameters.resolve(DESCRIPTOR, Map.of()), SETTINGS));
  }

  @Test
  void resolves_missing_parameters_to_their_defaults() {
    run(1, Map.of());

    assertThat(strategy.receivedParameters().integer(WINDOW)).isEqualTo(DEFAULT_WINDOW);
  }

  @Test
  void passes_the_requested_parameters_to_the_strategy() {
    run(1, Map.of(WINDOW, "9"));

    assertThat(strategy.receivedParameters().integer(WINDOW)).isEqualTo(9);
  }

  @Test
  void unknown_simulation_throws_not_found() {
    UUID unknown = UUID.fromString("00000000-0000-0000-0000-000000000099");

    assertThatThrownBy(() -> service.run(unknown, 0, DESCRIPTOR.id(), Map.of(), SETTINGS))
        .isInstanceOf(SimulationNotFoundException.class)
        .hasMessage("simulation not found: " + unknown);
    assertThat(strategy.receivedCandles()).isNull();
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, PATHS})
  void unknown_scenario_throws_scenario_not_found(int pathIndex) {
    assertThatThrownBy(() -> run(pathIndex, Map.of()))
        .isInstanceOf(ScenarioNotFoundException.class);
    assertThat(strategy.receivedCandles()).isNull();
  }

  @Test
  void scenario_not_found_message_uses_one_based_numbering() {
    assertThatThrownBy(() -> run(PATHS, Map.of()))
        .isInstanceOf(ScenarioNotFoundException.class)
        .hasMessage("No existe el escenario 3 de este activo");
  }

  @Test
  void unknown_strategy_is_rejected() {
    assertThatThrownBy(() -> service.run(TestSimulations.ID, 0, "foo", Map.of(), SETTINGS))
        .isInstanceOf(UnknownStrategyException.class)
        .hasMessage("No existe la estrategia «foo»");
  }

  @Test
  void invalid_parameters_propagate() {
    assertThatThrownBy(() -> run(0, Map.of("foo", "1")))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("foo"));
    assertThat(strategy.receivedCandles()).isNull();
  }

  @Test
  void same_request_gives_identical_result() {
    BacktestResult first = run(1, Map.of(WINDOW, "9"));
    BacktestResult second = run(1, Map.of(WINDOW, "9"));

    assertThat(second).isEqualTo(first);
  }
}
