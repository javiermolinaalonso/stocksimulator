package com.simulator.support;

import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.IndicatorLine;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.SignalExecution;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.TradingStrategy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Estrategia de prueba que devuelve siempre las señales e indicadores fijados al construirla. */
public final class ScriptedStrategy implements TradingStrategy {

  public static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor("scripted", "Scripted", List.of());

  public static final StrategyParameters PARAMETERS =
      StrategyParameters.resolve(DESCRIPTOR, Map.of());

  private final StrategyDescriptor descriptor;
  private final StrategySignals signals;
  private final SignalExecution execution;
  private List<Candle> receivedCandles;
  private StrategyParameters receivedParameters;

  public ScriptedStrategy(
      StrategyDescriptor descriptor, List<Signal> signals, List<IndicatorLine> indicators) {
    this(descriptor, signals, indicators, SignalExecution.NEXT_OPEN);
  }

  private ScriptedStrategy(
      StrategyDescriptor descriptor,
      List<Signal> signals,
      List<IndicatorLine> indicators,
      SignalExecution execution) {
    this.descriptor = descriptor;
    this.signals = new StrategySignals(signals, indicators);
    this.execution = execution;
  }

  public ScriptedStrategy(List<Signal> signals, List<IndicatorLine> indicators) {
    this(DESCRIPTOR, signals, indicators);
  }

  public ScriptedStrategy(List<Signal> signals) {
    this(signals, List.of());
  }

  // Un carácter por vela: 'B' = BUY, 'S' = SELL y cualquier otro = NONE.
  public static ScriptedStrategy of(String script) {
    return new ScriptedStrategy(signals(script));
  }

  public static ScriptedStrategy atClose(String script) {
    return new ScriptedStrategy(DESCRIPTOR, signals(script), List.of(), SignalExecution.SAME_CLOSE);
  }

  // Para catálogos con varias estrategias: cada una necesita su propio descriptor.
  public static ScriptedStrategy of(StrategyDescriptor descriptor, String script) {
    return new ScriptedStrategy(descriptor, signals(script), List.of());
  }

  public static ScriptedStrategy withId(String id) {
    return of(new StrategyDescriptor(id, "Scripted " + id, List.of()), "");
  }

  public static List<Signal> signals(String script) {
    List<Signal> signals = new ArrayList<>(script.length());
    for (char c : script.toCharArray()) {
      signals.add(
          switch (c) {
            case 'B' -> Signal.BUY;
            case 'S' -> Signal.SELL;
            default -> Signal.NONE;
          });
    }
    return signals;
  }

  @Override
  public StrategyDescriptor descriptor() {
    return descriptor;
  }

  @Override
  public SignalExecution execution() {
    return execution;
  }

  @Override
  public StrategySignals evaluate(List<Candle> candles, StrategyParameters parameters) {
    this.receivedCandles = candles;
    this.receivedParameters = parameters;
    return signals;
  }

  public List<Candle> receivedCandles() {
    return receivedCandles;
  }

  public StrategyParameters receivedParameters() {
    return receivedParameters;
  }
}
