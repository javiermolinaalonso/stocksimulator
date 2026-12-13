package com.simulator.domain.strategy.buythedip;

import com.simulator.domain.indicator.HighestCloseCalculator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.TradingStrategy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class BuyTheDipStrategy implements TradingStrategy {

  private static final String DRAWDOWN = "drawdown";
  private static final String PEAK_WINDOW = "peakWindow";

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "buy-the-dip",
          "Compra tras caídas",
          List.of(
              new PercentParameter(DRAWDOWN, "Caída desde máximos", 0.10, 0.01, 0.90),
              new IntegerParameter(PEAK_WINDOW, "Ventana de máximos (sesiones)", 252, 20, 1260)));

  private final HighestCloseCalculator calculator;

  public BuyTheDipStrategy(HighestCloseCalculator calculator) {
    this.calculator = Objects.requireNonNull(calculator, "calculator");
  }

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public StrategySignals evaluate(List<Candle> candles, StrategyParameters parameters) {
    double drawdown = parameters.decimal(DRAWDOWN);
    int peakWindow = parameters.integer(PEAK_WINDOW);
    List<Double> peaks = calculator.highestClose(candles, peakWindow);
    return new StrategySignals(
        dips(candles, peaks, drawdown), List.of(new IndicatorLine("Máximo " + peakWindow, peaks)));
  }

  // Señal de nivel, no de cruce: cada sesión en caída invierte el efectivo que haya, así se
  // invierten también las aportaciones mientras dure. La desigualdad es estricta: caer exactamente
  // X % no es caer más de X %.
  private static List<Signal> dips(List<Candle> candles, List<Double> peaks, double drawdown) {
    List<Signal> signals = new ArrayList<>(candles.size());
    for (int t = 0; t < candles.size(); t++) {
      double peak = peaks.get(t);
      signals.add((peak - candles.get(t).close()) / peak > drawdown ? Signal.BUY : Signal.NONE);
    }
    return signals;
  }
}
