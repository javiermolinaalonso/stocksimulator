package com.simulator.domain.engine;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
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

  private final TradingCalendar calendar;
  private final IntradayGenerator intradayGenerator;
  private final LongFunction<RandomProvider> randomFactory;

  public SimulationEngine(
      TradingCalendar calendar,
      IntradayGenerator intradayGenerator,
      LongFunction<RandomProvider> randomFactory) {
    this.calendar = Objects.requireNonNull(calendar, "calendar");
    this.intradayGenerator = Objects.requireNonNull(intradayGenerator, "intradayGenerator");
    this.randomFactory = Objects.requireNonNull(randomFactory, "randomFactory");
  }

  public SimulationResult simulate(UUID id, SimulationConfig config) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(config, "config");
    PriceProcess process = processFor(config);
    List<SimulatedPath> paths =
        IntStream.range(0, config.paths())
            .mapToObj(index -> simulatePath(index, config, process))
            .toList();
    return new SimulationResult(id, config, paths);
  }

  public SimulatedPath simulatePath(SimulationConfig config, int index) {
    Objects.requireNonNull(config, "config");
    if (index < 0 || index >= config.paths()) {
      throw new IllegalArgumentException("index must be >= 0 and < paths");
    }
    return simulatePath(index, config, processFor(config));
  }

  public static long scenarioSeed(long seed, int index) {
    return seed + index;
  }

  private static PriceProcess processFor(SimulationConfig config) {
    return new GeometricBrownianMotion(config.annualDrift(), config.annualVolatility());
  }

  private SimulatedPath simulatePath(int index, SimulationConfig config, PriceProcess process) {
    RandomProvider random = randomFactory.apply(scenarioSeed(config.seed(), index));
    double dailyLogVolatility =
        config.annualVolatility()
            / Math.sqrt(GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR);
    List<Candle> candles = new ArrayList<>(config.days());
    LocalDate date = config.startDate();
    double price = config.initialPrice();
    double volumeState = 0.0;

    for (int day = 0; day < config.days(); day++) {
      date = calendar.nextTradingDay(date);
      double overnightLogReturn = process.logReturn(OVERNIGHT_FRACTION, random);
      double intradayLogReturn = process.logReturn(INTRADAY_FRACTION, random);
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
