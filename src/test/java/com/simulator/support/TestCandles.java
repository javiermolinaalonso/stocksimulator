package com.simulator.support;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class TestCandles {

  public static final long VOLUME = 1000L;

  private TestCandles() {}

  // Cada fila es {open, close}; high/low se ajustan a ellos para cumplir las invariantes.
  public static List<Candle> of(double[][] openClose) {
    List<Candle> candles = new ArrayList<>(openClose.length);
    for (int i = 0; i < openClose.length; i++) {
      double open = openClose[i][0];
      double close = openClose[i][1];
      candles.add(
          new Candle(
              TestSimulations.START.plusDays(i),
              open,
              Math.max(open, close),
              Math.min(open, close),
              close,
              VOLUME));
    }
    return List.copyOf(candles);
  }

  // Como of, con la fecha de cada vela explícita.
  public static List<Candle> dated(List<LocalDate> dates, double[][] openClose) {
    if (dates.size() != openClose.length) {
      throw new IllegalArgumentException("one date per row is required");
    }
    List<Candle> shaped = of(openClose);
    List<Candle> candles = new ArrayList<>(dates.size());
    for (int i = 0; i < dates.size(); i++) {
      Candle c = shaped.get(i);
      candles.add(new Candle(dates.get(i), c.open(), c.high(), c.low(), c.close(), c.volume()));
    }
    return List.copyOf(candles);
  }

  // Cada fila es {open, close, volume}; high/low se ajustan como en of.
  public static List<Candle> openCloseVolume(double[][] rows) {
    List<Candle> candles = new ArrayList<>(rows.length);
    for (int i = 0; i < rows.length; i++) {
      double open = rows[i][0];
      double close = rows[i][1];
      candles.add(
          new Candle(
              TestSimulations.START.plusDays(i),
              open,
              Math.max(open, close),
              Math.min(open, close),
              close,
              (long) rows[i][2]));
    }
    return List.copyOf(candles);
  }

  // Velas de cada camino del motor con la semilla fija de TestSimulations.
  public static List<List<Candle>> simulated(int paths, int days) {
    return simulated(paths, days, TestSimulations.gbm(0.08, 0.25));
  }

  public static List<List<Candle>> simulated(int paths, int days, PriceModelSettings settings) {
    return TestSimulations.engine()
        .simulate(TestSimulations.ID, TestSimulations.config(paths, days, settings))
        .paths()
        .stream()
        .map(SimulatedPath::candles)
        .toList();
  }

  // Cada fila es {open, high, low, close}; el llamador garantiza las invariantes de vela.
  public static List<Candle> ohlc(double[][] rows) {
    List<Candle> candles = new ArrayList<>(rows.length);
    for (int i = 0; i < rows.length; i++) {
      double[] row = rows[i];
      candles.add(
          new Candle(TestSimulations.START.plusDays(i), row[0], row[1], row[2], row[3], VOLUME));
    }
    return List.copyOf(candles);
  }

  // Una vela por cierre con apertura = cierre, para estrategias que solo miran cierres.
  public static List<Candle> closingAt(double... closes) {
    double[][] openClose = new double[closes.length][];
    for (int i = 0; i < closes.length; i++) {
      openClose[i] = new double[] {closes[i], closes[i]};
    }
    return of(openClose);
  }

  // Una vela plana por fecha, para cruzar meses con calendarios explícitos.
  public static List<Candle> onDates(double price, LocalDate... dates) {
    List<Candle> candles = new ArrayList<>(dates.length);
    for (LocalDate date : dates) {
      candles.add(new Candle(date, price, price, price, price, VOLUME));
    }
    return List.copyOf(candles);
  }

  public static List<Candle> flat(int count, double price) {
    double[][] openClose = new double[count][];
    for (int i = 0; i < count; i++) {
      openClose[i] = new double[] {price, price};
    }
    return of(openClose);
  }
}
