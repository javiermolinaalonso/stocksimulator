package com.simulator.domain.strategy.movingaverage;

import com.simulator.domain.indicator.MovingAverageCalculator;
import com.simulator.domain.indicator.MovingAverageType;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.TradingStrategy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class MovingAverageCrossoverStrategy implements TradingStrategy {

  private static final String MA_TYPE = "maType";
  private static final String SHORT_WINDOW = "shortWindow";
  private static final String LONG_WINDOW = "longWindow";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "ma-crossover",
          "Cruce de medias",
          List.of(
              new ChoiceParameter(
                  MA_TYPE,
                  "Tipo de media",
                  MovingAverageType.SMA.name(),
                  Arrays.stream(MovingAverageType.values()).map(Enum::name).toList()),
              new IntegerParameter(SHORT_WINDOW, "Ventana corta", 7, 2, 200),
              new IntegerParameter(LONG_WINDOW, "Ventana larga", 21, 3, 400)));

  private final MovingAverageCalculator calculator;

  public MovingAverageCrossoverStrategy(MovingAverageCalculator calculator) {
    this.calculator = Objects.requireNonNull(calculator, "calculator");
  }

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public StrategySignals evaluate(List<Candle> candles, StrategyParameters parameters) {
    MovingAverageType type = MovingAverageType.valueOf(parameters.choice(MA_TYPE));
    int shortWindow = parameters.integer(SHORT_WINDOW);
    int longWindow = parameters.integer(LONG_WINDOW);
    if (shortWindow >= longWindow) {
      throw new InvalidStrategyParameterException(
          SHORT_WINDOW, "La ventana corta debe ser menor que la larga");
    }
    // Con L ≥ N la media larga existe, como mucho, en una sola vela y no puede haber cruce.
    if (longWindow >= candles.size()) {
      throw new InvalidStrategyParameterException(
          LONG_WINDOW, "No hay suficientes sesiones para esta ventana");
    }
    List<Double> shortAverage = calculator.movingAverage(candles, type, shortWindow);
    List<Double> longAverage = calculator.movingAverage(candles, type, longWindow);
    return new StrategySignals(
        crossings(candles.size(), shortAverage, longAverage),
        List.of(line(type, shortWindow, shortAverage), line(type, longWindow, longAverage)));
  }

  private static List<Signal> crossings(
      int size, List<Double> shortAverage, List<Double> longAverage) {
    List<Signal> signals = new ArrayList<>(size);
    signals.add(Signal.NONE);
    for (int t = 1; t < size; t++) {
      signals.add(
          cross(
              shortAverage.get(t - 1),
              longAverage.get(t - 1),
              shortAverage.get(t),
              longAverage.get(t)));
    }
    return signals;
  }

  // Desigualdades estrictas en t: tocar la otra media no es cruce; sin las cuatro medias, tampoco.
  private static Signal cross(
      Double previousShort, Double previousLong, Double currentShort, Double currentLong) {
    if (previousShort == null
        || previousLong == null
        || currentShort == null
        || currentLong == null) {
      return Signal.NONE;
    }
    if (previousShort <= previousLong && currentShort > currentLong) {
      return Signal.BUY;
    }
    if (previousShort >= previousLong && currentShort < currentLong) {
      return Signal.SELL;
    }
    return Signal.NONE;
  }

  private static IndicatorLine line(MovingAverageType type, int window, List<Double> values) {
    return new IndicatorLine(type.name() + " " + window, values);
  }
}
