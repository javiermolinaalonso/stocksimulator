package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;

public final class OptionStrikeGrid {

  private static final double SCALE_LOW = 100;
  private static final double SCALE_HIGH = 1000;
  // Fuera de este rango 10^|k| se acerca al desbordamiento y, en subnormales, la búsqueda de
  // década nunca llega a escala 100 (bucle infinito); se rechaza antes de calcular nada.
  private static final double MIN_SPOT = 1e-100;
  private static final double MAX_SPOT = 1e100;

  private record Band(long step, int percent) {}

  private OptionStrikeGrid() {}

  public static List<Double> strikes(double spot, LocalDate session, LocalDate expiry) {
    if (!(spot >= MIN_SPOT && spot <= MAX_SPOT)) {
      throw new IllegalArgumentException(
          "spot must be within [" + MIN_SPOT + ", " + MAX_SPOT + "]: " + spot);
    }
    ExpiryTenor tenor = ExpiryTenor.of(session, expiry);

    int k = decade(spot);
    double scaled = scale(spot, k);
    // Los strikes se acumulan como enteros: la unión de bandas deduplica por igualdad exacta y
    // el paso a precio es una única multiplicación o división por una potencia de 10 exacta.
    TreeSet<Long> ticks = new TreeSet<>();
    for (Band band : bands(tenor)) {
      double half = scaled * band.percent() / 100.0;
      long first = (long) Math.ceil((scaled - half) / band.step());
      long last = (long) Math.floor((scaled + half) / band.step());
      for (long n = first; n <= last; n++) {
        ticks.add(n * band.step());
      }
    }
    return ticks.stream().map(tick -> price(tick, k)).toList();
  }

  // Pasos y anchuras en unidades de la tabla (spot en [100, 1000)); los porcentajes no escalan.
  private static List<Band> bands(ExpiryTenor tenor) {
    return switch (tenor) {
      case ZERO_DTE -> List.of(new Band(1, 5), new Band(5, 10));
      case MONTHLY -> List.of(new Band(5, 10), new Band(10, 25));
      case QUARTERLY -> List.of(new Band(10, 20), new Band(50, 50));
    };
  }

  // Búsqueda por comparación en lugar de floor(log10): log10 redondea mal cerca de las
  // potencias de 10 y movería el spot a la década equivocada.
  private static int decade(double spot) {
    int k = 0;
    while (scale(spot, k) >= SCALE_HIGH) {
      k++;
    }
    while (scale(spot, k) < SCALE_LOW) {
      k--;
    }
    return k;
  }

  // Dividir (k >= 0) o multiplicar (k < 0) por 10^|k|, que es exacta en double, evita usar
  // 10^k con k negativo, que no es representable (47.6 != 476 * 0.1).
  private static double scale(double value, int k) {
    return k >= 0 ? value / Math.pow(10, k) : value * Math.pow(10, -k);
  }

  private static double price(long tick, int k) {
    return k >= 0 ? tick * Math.pow(10, k) : tick / Math.pow(10, -k);
  }
}
