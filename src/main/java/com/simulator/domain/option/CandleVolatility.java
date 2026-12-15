package com.simulator.domain.option;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.LogReturns;
import com.simulator.domain.statistics.RealizedStatistics;
import java.util.List;
import java.util.Objects;

public record CandleVolatility(
    double shortTermVolatility,
    double longRunVolatility,
    double downsideSemideviation,
    double upsideSemideviation) {

  public static final int HISTORY_SESSIONS = GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
  public static final double EWMA_DECAY = 0.94;

  private static final int TRADING_DAYS_PER_YEAR =
      GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;

  public static CandleVolatility at(List<Candle> candles, int sessionIndex) {
    Objects.requireNonNull(candles, "candles");
    if (sessionIndex < HISTORY_SESSIONS || sessionIndex >= candles.size()) {
      throw new IllegalArgumentException(
          "La sesión %d no tiene al menos %d sesiones previas dentro de las %d velas"
              .formatted(sessionIndex, HISTORY_SESSIONS, candles.size()));
    }
    List<Candle> window = candles.subList(sessionIndex - HISTORY_SESSIONS, sessionIndex + 1);
    double[] returns = LogReturns.of(window);
    return new CandleVolatility(
        Math.sqrt(TRADING_DAYS_PER_YEAR * ewmaVariance(returns)),
        RealizedStatistics.annualizedVolatility(window).getAsDouble(),
        semideviation(returns, -1),
        semideviation(returns, 1));
  }

  public double semideviationRatio() {
    if (upsideSemideviation == 0) {
      return downsideSemideviation > 0 ? Double.POSITIVE_INFINITY : 1.0;
    }
    return downsideSemideviation / upsideSemideviation;
  }

  // Semilla con la media de r² de la ventana en lugar de la historia completa: el peso de la
  // semilla tras 252 pasos es 0,94^252 ≈ 1,7e-7, así que la estimación solo depende de 253 velas.
  private static double ewmaVariance(double[] returns) {
    double variance = 0;
    for (double r : returns) {
      variance += r * r;
    }
    variance /= returns.length;
    for (double r : returns) {
      variance = EWMA_DECAY * variance + (1 - EWMA_DECAY) * r * r;
    }
    return variance;
  }

  // Cada lado se promedia con su propio recuento, así que un lado sin retornos vale 0; los
  // retornos exactamente 0 no pertenecen a ninguno.
  private static double semideviation(double[] returns, int sign) {
    double sumSquares = 0;
    int count = 0;
    for (double r : returns) {
      if (r * sign > 0) {
        sumSquares += r * r;
        count++;
      }
    }
    return count == 0 ? 0 : Math.sqrt(TRADING_DAYS_PER_YEAR * sumSquares / count);
  }
}
