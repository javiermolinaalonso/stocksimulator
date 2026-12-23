package com.simulator.domain.strategy.weekday;

import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.SignalExecution;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.domain.strategy.TradingStrategy;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

public final class WeekdayStrategy implements TradingStrategy {

  private static final String BUY_DAY = "buyDay";
  private static final String SELL_DAY = "sellDay";

  // Etiquetas fijas porque DayOfWeek.getDisplayName depende de los datos de locale de la JVM. Su
  // posición es la de DayOfWeek: la primera es lunes.
  private static final List<String> DAYS =
      List.of("Lunes", "Martes", "Miércoles", "Jueves", "Viernes");

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "weekday",
          "Día de la semana",
          List.of(
              new ChoiceParameter(BUY_DAY, "Día de compra", "Lunes", DAYS),
              new ChoiceParameter(SELL_DAY, "Día de venta", "Viernes", DAYS)));

  @Override
  public StrategyDescriptor descriptor() {
    return DESCRIPTOR;
  }

  @Override
  public SignalExecution execution() {
    return SignalExecution.SAME_CLOSE;
  }

  @Override
  public StrategySignals evaluate(List<Candle> candles, StrategyParameters parameters) {
    DayOfWeek buyDay = dayOfWeek(parameters.choice(BUY_DAY));
    DayOfWeek sellDay = dayOfWeek(parameters.choice(SELL_DAY));
    if (buyDay == sellDay) {
      throw new InvalidStrategyParameterException(
          SELL_DAY, "El día de venta debe ser distinto del de compra");
    }
    return new StrategySignals(orders(candles, buyDay, sellDay), List.of());
  }

  private static DayOfWeek dayOfWeek(String label) {
    return DayOfWeek.of(DAYS.indexOf(label) + 1);
  }

  private static List<Signal> orders(List<Candle> candles, DayOfWeek buyDay, DayOfWeek sellDay) {
    List<Signal> signals = new ArrayList<>(candles.size());
    boolean invested = false;
    int last = candles.size() - 1;
    for (int t = 0; t <= last; t++) {
      LocalDate date = candles.get(t).date();
      // En la última sesión no se abre nada: comprar y liquidar al mismo cierre no tiene recorrido.
      boolean staysInvested =
          t == last
              ? invested && date.getDayOfWeek() != sellDay
              : coversNextSession(date, candles.get(t + 1).date(), buyDay, sellDay);
      signals.add(order(invested, staysInvested));
      invested = staysInvested;
    }
    return signals;
  }

  // Usar la fecha de la sesión siguiente no mira al futuro: el calendario bursátil se conoce de
  // antemano.
  private static boolean coversNextSession(
      LocalDate date, LocalDate nextSession, DayOfWeek buyDay, DayOfWeek sellDay) {
    LocalDate sale =
        date.with(TemporalAdjusters.previousOrSame(buyDay)).with(TemporalAdjusters.next(sellDay));
    return !nextSession.isAfter(sale);
  }

  private static Signal order(boolean invested, boolean staysInvested) {
    if (invested == staysInvested) {
      return Signal.NONE;
    }
    return staysInvested ? Signal.BUY : Signal.SELL;
  }
}
