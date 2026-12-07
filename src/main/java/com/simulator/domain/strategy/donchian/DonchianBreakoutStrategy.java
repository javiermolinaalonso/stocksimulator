package com.simulator.domain.strategy.donchian;

import com.simulator.domain.indicator.ChannelBound;
import com.simulator.domain.indicator.PriceChannelCalculator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.TradingStrategy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class DonchianBreakoutStrategy implements TradingStrategy {

  private static final String ENTRY_WINDOW = "entryWindow";
  private static final String EXIT_WINDOW = "exitWindow";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "donchian-breakout",
          "Ruptura de canal Donchian",
          List.of(
              new IntegerParameter(ENTRY_WINDOW, "Entrada", 20, 2, 250),
              new IntegerParameter(EXIT_WINDOW, "Salida", 10, 2, 250)));

  private final PriceChannelCalculator calculator;

  public DonchianBreakoutStrategy(PriceChannelCalculator calculator) {
    this.calculator = Objects.requireNonNull(calculator, "calculator");
  }

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public StrategySignals evaluate(List<Candle> candles, StrategyParameters parameters) {
    int entryWindow = parameters.integer(ENTRY_WINDOW);
    int exitWindow = parameters.integer(EXIT_WINDOW);
    requireChannel(ENTRY_WINDOW, entryWindow, candles.size());
    requireChannel(EXIT_WINDOW, exitWindow, candles.size());
    List<Double> upper = calculator.channel(candles, ChannelBound.UPPER, entryWindow);
    List<Double> lower = calculator.channel(candles, ChannelBound.LOWER, exitWindow);
    return new StrategySignals(
        breakouts(candles, upper, lower),
        List.of(
            new IndicatorLine("Máximo " + entryWindow, upper),
            new IndicatorLine("Mínimo " + exitWindow, lower)));
  }

  // El primer canal existe en t = ventana; con ventana ≥ N no hay ninguna vela que pueda romperlo.
  private static void requireChannel(String parameter, int window, int candleCount) {
    if (window >= candleCount) {
      throw new InvalidStrategyParameterException(
          parameter, "No hay suficientes sesiones para esta ventana");
    }
  }

  // La estrategia lleva su propia posición para que las señales alternen BUY, SELL, … y coincidan
  // con las órdenes que ejecuta el motor de backtest.
  private static List<Signal> breakouts(
      List<Candle> candles, List<Double> upper, List<Double> lower) {
    List<Signal> signals = new ArrayList<>(candles.size());
    boolean inPosition = false;
    for (int t = 0; t < candles.size(); t++) {
      double close = candles.get(t).close();
      Signal signal = inPosition ? exit(close, lower.get(t)) : entry(close, upper.get(t));
      if (signal != Signal.NONE) {
        inPosition = !inPosition;
      }
      signals.add(signal);
    }
    return signals;
  }

  // Desigualdades estrictas: igualar el canal no es romperlo; sin línea, no hay ruptura.
  private static Signal entry(double close, Double upper) {
    return upper != null && close > upper ? Signal.BUY : Signal.NONE;
  }

  private static Signal exit(double close, Double lower) {
    return lower != null && close < lower ? Signal.SELL : Signal.NONE;
  }
}
