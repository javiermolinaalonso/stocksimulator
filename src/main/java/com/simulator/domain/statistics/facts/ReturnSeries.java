package com.simulator.domain.statistics.facts;

import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.LogReturns;
import java.util.List;
import java.util.Objects;

// Clase y no record: con componentes array, equals y hashCode de un record compararían
// referencias.
public final class ReturnSeries {

  private final List<Candle> candles;
  private final double[] returns;
  private final double[] absoluteReturns;
  private final double[] gaps;
  private final double[] simpleReturns;
  private final double[] volumes;

  private ReturnSeries(
      List<Candle> candles,
      double[] returns,
      double[] absoluteReturns,
      double[] gaps,
      double[] simpleReturns,
      double[] volumes) {
    this.candles = candles;
    this.returns = returns;
    this.absoluteReturns = absoluteReturns;
    this.gaps = gaps;
    this.simpleReturns = simpleReturns;
    this.volumes = volumes;
  }

  public static ReturnSeries of(List<Candle> candles) {
    Objects.requireNonNull(candles, "candles");
    double[] returns = LogReturns.of(candles);
    int n = returns.length;
    double[] absoluteReturns = new double[n];
    double[] gaps = new double[n];
    double[] simpleReturns = new double[n];
    double[] volumes = new double[n];
    for (int t = 1; t <= n; t++) {
      Candle previous = candles.get(t - 1);
      Candle current = candles.get(t);
      absoluteReturns[t - 1] = Math.abs(returns[t - 1]);
      gaps[t - 1] = current.open() / previous.close() - 1;
      simpleReturns[t - 1] = current.close() / previous.close() - 1;
      // El volumen de la sesión t es el que acompaña a r_t; el de la primera vela no tiene
      // rendimiento con el que emparejarse.
      volumes[t - 1] = current.volume();
    }
    return new ReturnSeries(
        List.copyOf(candles), returns, absoluteReturns, gaps, simpleReturns, volumes);
  }

  public int size() {
    return returns.length;
  }

  public double[] returns() {
    return returns.clone();
  }

  public double[] absoluteReturns() {
    return absoluteReturns.clone();
  }

  public double[] gaps() {
    return gaps.clone();
  }

  public double[] simpleReturns() {
    return simpleReturns.clone();
  }

  public double[] volumes() {
    return volumes.clone();
  }

  // Se conservan las velas para que la volatilidad del informe salga de RealizedStatistics y sea,
  // bit a bit, la de la ficha de un ticker real.
  List<Candle> candles() {
    return candles;
  }
}
