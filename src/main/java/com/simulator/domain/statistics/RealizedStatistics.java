package com.simulator.domain.statistics;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.model.Candle;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

public final class RealizedStatistics {

  private static final int TRADING_DAYS_PER_YEAR =
      GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;

  private RealizedStatistics() {}

  public static OptionalDouble annualizedReturn(List<Candle> candles) {
    Objects.requireNonNull(candles, "candles");
    int sessions = candles.size();
    if (sessions < 2) {
      return OptionalDouble.empty();
    }
    double growth = candles.getLast().close() / candles.getFirst().close();
    double periodsPerYear = (double) TRADING_DAYS_PER_YEAR / (sessions - 1);
    double annualized = Math.pow(growth, periodsPerYear) - 1;
    // Con pocas sesiones y un salto grande la potencia desborda; un valor no finito no se puede
    // representar en la API, así que la métrica queda vacía como con menos de dos sesiones.
    return Double.isFinite(annualized) ? OptionalDouble.of(annualized) : OptionalDouble.empty();
  }

  // Desviación muestral (divisor m − 1), la misma que la serie móvil de web/src/volatility.ts,
  // para que esta cifra sirva de línea de referencia de esa serie.
  public static OptionalDouble annualizedVolatility(List<Candle> candles) {
    Objects.requireNonNull(candles, "candles");
    if (candles.size() < 3) {
      return OptionalDouble.empty();
    }
    double[] logReturns = logReturns(candles);
    double variance = sumOfSquaredDeviations(logReturns) / (logReturns.length - 1);
    return OptionalDouble.of(Math.sqrt(variance * TRADING_DAYS_PER_YEAR));
  }

  // ln(c_t / c_{t−1}) en lugar de ln(c_t) − ln(c_{t−1}): con cierres de orden 100 la resta
  // cancela casi toda la mantisa y deja un error absoluto de ~1e-15 por rendimiento.
  private static double[] logReturns(List<Candle> candles) {
    double[] returns = new double[candles.size() - 1];
    for (int t = 1; t < candles.size(); t++) {
      returns[t - 1] = Math.log(candles.get(t).close() / candles.get(t - 1).close());
    }
    return returns;
  }

  // Dos pasadas (media y luego desviaciones) en lugar de Σx² − n·x̄², que cancela cuando los
  // rendimientos son casi iguales y puede dar una varianza negativa.
  private static double sumOfSquaredDeviations(double[] values) {
    double sum = 0;
    for (double value : values) {
      sum += value;
    }
    double mean = sum / values.length;
    double squares = 0;
    for (double value : values) {
      double deviation = value - mean;
      squares += deviation * deviation;
    }
    return squares;
  }
}
