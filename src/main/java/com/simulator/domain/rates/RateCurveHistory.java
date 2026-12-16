package com.simulator.domain.rates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/** Curva de tipos vigente en cada sesión a partir de los puntos guardados de cada serie. */
public final class RateCurveHistory {

  private final Map<RateSeries, NavigableMap<LocalDate, RateCurve.Node>> nodesBySeries =
      new EnumMap<>(RateSeries.class);
  private final RateCurve fallback;

  public RateCurveHistory(List<RatePoint> points, double fallbackRate) {
    Objects.requireNonNull(points, "points");
    if (!Double.isFinite(fallbackRate)) {
      throw new IllegalArgumentException("El tipo de reserva debe ser finito: " + fallbackRate);
    }
    for (RateSeries series : RateSeries.values()) {
      nodesBySeries.put(series, new TreeMap<>());
    }
    for (RatePoint point : points) {
      Objects.requireNonNull(point, "point");
      RateCurve.Node node = new RateCurve.Node(point.tenorYears(), point.rate());
      if (nodesBySeries.get(point.series()).put(point.date(), node) != null) {
        throw new IllegalArgumentException(
            "Punto duplicado para " + point.series() + " en " + point.date());
      }
    }
    fallback = RateCurve.flat(fallbackRate);
  }

  public RateCurve at(LocalDate session) {
    Objects.requireNonNull(session, "session");
    List<RateCurve.Node> nodes = new ArrayList<>();
    // Cada serie se busca por separado: las series pueden no cerrar los mismos días.
    for (NavigableMap<LocalDate, RateCurve.Node> series : nodesBySeries.values()) {
      Map.Entry<LocalDate, RateCurve.Node> latest = series.floorEntry(session);
      if (latest != null) {
        nodes.add(latest.getValue());
      }
    }
    return nodes.isEmpty() ? fallback : RateCurve.of(nodes);
  }
}
