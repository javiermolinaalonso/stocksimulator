package com.simulator.domain.market;

import com.simulator.domain.model.Candle;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Stream;

public final class AdjustedCandles {

  private AdjustedCandles() {}

  public static List<Candle> of(List<MarketSession> sessions, LocalDate from, LocalDate to) {
    Objects.requireNonNull(sessions, "sessions");
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    if (from.isAfter(to)) {
      throw new IllegalArgumentException("from must not be after to");
    }
    // TreeMap ordena por fecha y put sustituye, así que una fecha repetida conserva la última.
    Map<LocalDate, MarketSession> byDate = new TreeMap<>();
    for (MarketSession session : sessions) {
      if (isWithin(session.date(), from, to) && isComplete(session)) {
        byDate.put(session.date(), session);
      }
    }
    return byDate.values().stream().map(AdjustedCandles::toCandle).toList();
  }

  private static boolean isWithin(LocalDate date, LocalDate from, LocalDate to) {
    return !date.isBefore(from) && !date.isAfter(to);
  }

  private static boolean isComplete(MarketSession session) {
    return Stream.of(
                session.open(),
                session.high(),
                session.low(),
                session.close(),
                session.adjustedClose())
            .allMatch(AdjustedCandles::isFinitePositive)
        && session.volume() != null
        && session.volume() >= 0;
  }

  private static boolean isFinitePositive(Double price) {
    return price != null && Double.isFinite(price) && price > 0;
  }

  // adjustedClose / close es el factor acumulado de splits y dividendos que la fuente solo aplica
  // al cierre; se extiende a open, high y low para que toda la vela quede en la misma escala. El
  // cierre ajustado se toma tal cual (es close * factor) para no añadir un redondeo.
  // Ajustar puede dejar high o low dentro del cuerpo si la sesión ya era incoherente; ampliarlos
  // con open y close restablece low <= min(open, close) <= max(open, close) <= high.
  private static Candle toCandle(MarketSession session) {
    double factor = session.adjustedClose() / session.close();
    double open = session.open() * factor;
    double close = session.adjustedClose();
    double high = Math.max(session.high() * factor, Math.max(open, close));
    double low = Math.min(session.low() * factor, Math.min(open, close));
    return new Candle(session.date(), open, high, low, close, session.volume());
  }
}
