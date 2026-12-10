package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.support.FixedRandom;
import com.simulator.support.RecordingPriceModel;
import com.simulator.support.StatefulPriceModel;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import org.junit.jupiter.api.Test;

class SimulationEnginePathStateTest {

  private static final LocalDate START = LocalDate.of(2026, 1, 2);

  private final StatefulPriceModel model = new StatefulPriceModel();

  private SimulationEngine engine(LongFunction<RandomProvider> randomFactory) {
    return engine(new BrownianBridgeIntradayGenerator(), randomFactory);
  }

  private SimulationEngine engine(
      IntradayGenerator generator, LongFunction<RandomProvider> randomFactory) {
    return new SimulationEngine(
        TradingCalendar.weekdays(), generator, randomFactory, new PriceModels(List.of(model)));
  }

  private SimulationConfig config(int paths, int days) {
    return new SimulationConfig(
        "ACME", START, days, paths, TestSimulations.SEED, 100.0, model.defaultSettings());
  }

  private static List<Candle> candlesOf(SimulationResult result, int index) {
    return result.paths().get(index).candles();
  }

  @Test
  void every_path_starts_from_the_same_state() {
    SimulationEngine engine = engine(seed -> new FixedRandom(0.3));

    SimulationResult result = engine.simulate(TestSimulations.ID, config(3, 20));

    assertThat(candlesOf(result, 1)).isEqualTo(candlesOf(result, 0));
    assertThat(candlesOf(result, 2)).isEqualTo(candlesOf(result, 0));
  }

  @Test
  void starts_one_state_per_path() {
    SimulationEngine engine = engine(SeededRandomProvider::new);

    engine.simulate(TestSimulations.ID, config(3, 5));
    assertThat(model.startPathCalls()).isEqualTo(3);

    engine.simulatePath(config(3, 5), 1);
    assertThat(model.startPathCalls()).isEqualTo(4);
  }

  @Test
  void a_path_does_not_depend_on_how_many_paths_are_simulated() {
    SimulationEngine engine = engine(SeededRandomProvider::new);

    SimulationResult five = engine.simulate(TestSimulations.ID, config(5, 30));
    SimulationResult four = engine.simulate(TestSimulations.ID, config(4, 30));

    assertThat(candlesOf(four, 3)).isEqualTo(candlesOf(five, 3));
    assertThat(engine.simulatePath(config(5, 30), 3).candles()).isEqualTo(candlesOf(five, 3));
  }

  @Test
  void a_path_does_not_depend_on_the_order() {
    SimulationEngine engine = engine(SeededRandomProvider::new);
    SimulationConfig config = config(3, 30);
    SimulationResult batch = engine.simulate(TestSimulations.ID, config);

    SimulatedPath twoFirst = engine.simulatePath(config, 2);
    SimulatedPath zeroSecond = engine.simulatePath(config, 0);
    SimulatedPath zeroFirst = engine.simulatePath(config, 0);
    SimulatedPath twoSecond = engine.simulatePath(config, 2);

    assertThat(zeroSecond).isEqualTo(zeroFirst);
    assertThat(twoSecond).isEqualTo(twoFirst);
    assertThat(zeroFirst.candles()).isEqualTo(candlesOf(batch, 0));
    assertThat(twoFirst.candles()).isEqualTo(candlesOf(batch, 2));
  }

  @Test
  void reads_the_daily_volatility_of_the_path_state() {
    List<Double> received = new ArrayList<>();
    IntradayGenerator recorder =
        (date, open, close, logVolatility, volume, random) -> {
          received.add(logVolatility);
          return new Candle(
              date, open, Math.max(open, close), Math.min(open, close), close, volume);
        };
    int days = 10;

    engine(recorder, seed -> new FixedRandom(2.0)).simulatePath(config(1, days), 0);

    // La réplica lee la volatilidad antes de los sorteos del día, como el motor.
    StatefulPriceModel.GarchProcess replica = new StatefulPriceModel.GarchProcess();
    FixedRandom random = new FixedRandom(2.0);
    List<Double> expected = new ArrayList<>();
    for (int day = 0; day < days; day++) {
      expected.add(replica.dailyLogVolatility());
      replica.logReturn(SimulationEngine.OVERNIGHT_FRACTION, random);
      replica.logReturn(SimulationEngine.INTRADAY_FRACTION, random);
    }
    assertThat(received).containsExactlyElementsOf(expected);
    assertThat(expected.stream().distinct().count()).isGreaterThan(1);
  }

  @Test
  void ends_each_session_once_after_both_returns() {
    RecordingPriceModel recording = new RecordingPriceModel();
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            SeededRandomProvider::new,
            new PriceModels(List.of(recording)));
    SimulationConfig config =
        new SimulationConfig(
            "ACME", START, 3, 1, TestSimulations.SEED, 100.0, recording.defaultSettings());

    engine.simulatePath(config, 0);

    List<String> session =
        List.of(
            RecordingPriceModel.DAILY_LOG_VOLATILITY,
            RecordingPriceModel.logReturn(SimulationEngine.OVERNIGHT_FRACTION),
            RecordingPriceModel.logReturn(SimulationEngine.INTRADAY_FRACTION),
            RecordingPriceModel.END_SESSION);
    assertThat(recording.calls()).containsExactlyElementsOf(repeat(session, 3));
  }

  private static List<String> repeat(List<String> block, int times) {
    List<String> all = new ArrayList<>();
    for (int i = 0; i < times; i++) {
      all.addAll(block);
    }
    return all;
  }

  @Test
  void keeps_ohlc_invariants_and_non_negative_volume() {
    SimulationResult result =
        engine(SeededRandomProvider::new).simulate(TestSimulations.ID, config(4, 60));

    assertThat(result.paths()).hasSize(4);
    assertThat(result.paths())
        .flatExtracting(SimulatedPath::candles)
        .hasSize(4 * 60)
        .allSatisfy(c -> {
          assertThat(c.low()).isLessThanOrEqualTo(Math.min(c.open(), c.close()));
          assertThat(c.high()).isGreaterThanOrEqualTo(Math.max(c.open(), c.close()));
          assertThat(c.volume()).isGreaterThanOrEqualTo(0L);
        });
  }

  @Test
  void rejects_null_models() {
    assertThatThrownBy(() ->
            new SimulationEngine(
                TradingCalendar.weekdays(),
                new BrownianBridgeIntradayGenerator(),
                SeededRandomProvider::new,
                null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("models");
  }

  @Test
  void rejects_an_unknown_model_id() {
    SimulationEngine engine = engine(SeededRandomProvider::new);
    SimulationConfig unknown =
        new SimulationConfig(
            "ACME", START, 5, 2, 1L, 100.0, new PriceModelSettings("nope", Map.of()));

    assertThatThrownBy(() -> engine.simulate(TestSimulations.ID, unknown))
        .isInstanceOf(UnknownPriceModelException.class);
    assertThatThrownBy(() -> engine.simulatePath(unknown, 0))
        .isInstanceOf(UnknownPriceModelException.class);
  }

  @Test
  void rejects_hand_built_settings_with_an_invalid_parameter() {
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            SeededRandomProvider::new,
            PriceModels.standard());
    SimulationConfig invalid =
        new SimulationConfig(
            "ACME",
            START,
            5,
            2,
            1L,
            100.0,
            new PriceModelSettings("gbm", Map.of("annualVolatility", "5")));

    assertThatThrownBy(() -> engine.simulate(TestSimulations.ID, invalid))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("annualVolatility"));
    assertThatThrownBy(() -> engine.simulatePath(invalid, 0))
        .isInstanceOf(InvalidStrategyParameterException.class);
  }
}
