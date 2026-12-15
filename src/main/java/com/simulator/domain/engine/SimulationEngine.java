package com.simulator.domain.engine;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PathWithVolatility;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.strategy.StrategyParameters;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.stream.IntStream;

public final class SimulationEngine {

  static final double OVERNIGHT_FRACTION = 0.35;
  static final double INTRADAY_FRACTION = 1 - OVERNIGHT_FRACTION;
  static final long BASE_VOLUME = 1_000_000L;
  static final double VOLUME_PERSISTENCE = 0.6;
  static final double VOLUME_NOISE = 0.55;
  static final double GAP_VOLUME_SENSITIVITY = 1.5;
  static final double MOVE_VOLUME_SENSITIVITY = 0.35;

  private static final Consumer<PriceProcess> NO_FORECASTS = process -> {};

  private final TradingCalendar calendar;
  private final IntradayGenerator intradayGenerator;
  private final LongFunction<RandomProvider> randomFactory;
  private final PriceModels models;

  public SimulationEngine(
      TradingCalendar calendar,
      IntradayGenerator intradayGenerator,
      LongFunction<RandomProvider> randomFactory) {
    this(calendar, intradayGenerator, randomFactory, PriceModels.standard());
  }

  public SimulationEngine(
      TradingCalendar calendar,
      IntradayGenerator intradayGenerator,
      LongFunction<RandomProvider> randomFactory,
      PriceModels models) {
    this.calendar = Objects.requireNonNull(calendar, "calendar");
    this.intradayGenerator = Objects.requireNonNull(intradayGenerator, "intradayGenerator");
    this.randomFactory = Objects.requireNonNull(randomFactory, "randomFactory");
    this.models = Objects.requireNonNull(models, "models");
  }

  public SimulationResult simulate(UUID id, SimulationConfig config) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(config, "config");
    Function<RandomProvider, PriceProcess> pathStates = pathStates(config);
    List<SimulatedPath> paths =
        IntStream.range(0, config.paths())
            .mapToObj(index -> simulatePath(index, config, pathStates, NO_FORECASTS))
            .toList();
    return new SimulationResult(id, config, paths);
  }

  public SimulatedPath simulatePath(SimulationConfig config, int index) {
    requireIndexInRange(config, index);
    return simulatePath(index, config, pathStates(config), NO_FORECASTS);
  }

  // Misma ruta de código que simulatePath: las velas salen idénticas porque leer la volatilidad no
  // sortea nada ni cambia el estado del proceso.
  public PathWithVolatility tracePath(SimulationConfig config, int index) {
    requireIndexInRange(config, index);
    List<Double> forecasts = new ArrayList<>(config.days());
    SimulatedPath path =
        simulatePath(
            index,
            config,
            pathStates(config),
            process -> forecasts.add(process.dailyLogVolatility()));
    return new PathWithVolatility(path, forecasts);
  }

  private static void requireIndexInRange(SimulationConfig config, int index) {
    Objects.requireNonNull(config, "config");
    if (index < 0 || index >= config.paths()) {
      throw new IllegalArgumentException("index must be >= 0 and < paths");
    }
  }

  public static long scenarioSeed(long seed, int index) {
    return seed + index;
  }

  // El modelo, sus parámetros y la cadena de regímenes se resuelven una vez; el estado, uno nuevo
  // por cada camino. Con perfil, el régimen inicial es el primer sorteo del camino; sin perfil no
  // hay ningún sorteo extra y los caminos coinciden bit a bit con los del modelo sin regímenes.
  private Function<RandomProvider, PriceProcess> pathStates(SimulationConfig config) {
    PriceModel model = models.find(config.model().modelId());
    StrategyParameters parameters =
        StrategyParameters.resolve(model.descriptor(), config.model().parameters());
    return models
        .marketRegimes(config.model())
        .<Function<RandomProvider, PriceProcess>>map(
            chain -> random -> ((RegimeAwarePriceModel) model).startPath(parameters, chain, random))
        .orElse(random -> model.startPath(parameters));
  }

  private SimulatedPath simulatePath(
      int index,
      SimulationConfig config,
      Function<RandomProvider, PriceProcess> pathStates,
      Consumer<PriceProcess> forecasts) {
    RandomProvider random = randomFactory.apply(scenarioSeed(config.seed(), index));
    PriceProcess process = pathStates.apply(random);
    List<Candle> candles = new ArrayList<>(config.days());
    LocalDate date = config.startDate();
    double price = config.initialPrice();
    double volumeState = 0.0;

    for (int day = 0; day < config.days(); day++) {
      date = calendar.nextTradingDay(date);
      // Se lee antes de los sorteos: con memoria, la volatilidad del día depende del anterior.
      double dailyLogVolatility = process.dailyLogVolatility();
      double overnightLogReturn = process.logReturn(OVERNIGHT_FRACTION, random);
      double intradayLogReturn = process.logReturn(INTRADAY_FRACTION, random);
      process.endSession();
      // El colector lee tras endSession, cuando el proceso ya incorpora el choque del día: es
      // σ(t+1 | t), no σ(t | t−1). Recibe el proceso y no el valor para que simulate no lea de más.
      forecasts.accept(process);
      double open = price * Math.exp(overnightLogReturn);
      double close = open * Math.exp(intradayLogReturn);
      volumeState = VOLUME_PERSISTENCE * volumeState + VOLUME_NOISE * random.nextGaussian();
      long volume =
          volumeFor(volumeState, overnightLogReturn, intradayLogReturn, dailyLogVolatility);
      candles.add(
          intradayGenerator.generate(date, open, close, dailyLogVolatility, volume, random));
      price = close;
    }

    return new SimulatedPath(index, candles);
  }

  static long volumeFor(
      double logVolumeState,
      double overnightLogReturn,
      double intradayLogReturn,
      double dailyLogVolatility) {
    double activity = 1.0;
    if (dailyLogVolatility > 0) {
      double gapRatio = Math.abs(overnightLogReturn) / dailyLogVolatility;
      double moveRatio = Math.abs(overnightLogReturn + intradayLogReturn) / dailyLogVolatility;
      activity += GAP_VOLUME_SENSITIVITY * gapRatio + MOVE_VOLUME_SENSITIVITY * moveRatio;
    }
    return Math.max(0L, Math.round(BASE_VOLUME * Math.exp(logVolumeState) * activity));
  }
}
