package com.simulator.domain.forecast.range;

import com.simulator.domain.forecast.HorizonForecast;
import com.simulator.domain.forecast.PriceInterval;
import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.RealizedStatistics;
import java.time.LocalDate;
import java.util.List;

// No conserva el HorizonForecast: retendría la distribución entera de cada corte.
public record RangeOutcome(
    int cutIndex,
    LocalDate cutDate,
    LocalDate expiryDate,
    double cutClose,
    PriceInterval inner,
    PriceInterval outer,
    double finalClose,
    double lowest,
    double highest,
    double recentVolatility) {

  private static final int VOLATILITY_RETURNS = 20;

  public static RangeOutcome of(HorizonForecast forecast, RangeIntervals intervals) {
    List<Candle> history = forecast.history();
    int volatilityCandles = VOLATILITY_RETURNS + 1;
    if (history.size() < volatilityCandles) {
      throw new IllegalArgumentException(
          "at least " + volatilityCandles + " candles are required: " + history.size());
    }
    List<Candle> future = forecast.future();
    return new RangeOutcome(
        forecast.cutIndex(),
        forecast.cut().date(),
        forecast.expiry().date(),
        forecast.cut().close(),
        forecast.distribution().interval(intervals.inner()),
        forecast.distribution().interval(intervals.outer()),
        forecast.expiry().close(),
        future.stream().mapToDouble(Candle::low).min().getAsDouble(),
        future.stream().mapToDouble(Candle::high).max().getAsDouble(),
        RealizedStatistics.annualizedVolatility(
                history.subList(history.size() - volatilityCandles, history.size()))
            .getAsDouble());
  }

  public RangePosition position() {
    if (finalClose < outer.lower()) {
      return RangePosition.BELOW;
    }
    if (finalClose > outer.upper()) {
      return RangePosition.ABOVE;
    }
    if (finalClose < inner.lower() || finalClose > inner.upper()) {
      return RangePosition.OUTER_ONLY;
    }
    return RangePosition.INSIDE_INNER;
  }

  /** Distancia a la banda exterior como fracción del cierre del corte; 0 dentro de ella. */
  public double missSize() {
    double beyond = Math.max(outer.lower() - finalClose, finalClose - outer.upper());
    return Math.max(0, beyond) / cutClose;
  }

  // La banda exterior del vencimiento durante todo el plazo, no la de cada sesión intermedia: es
  // la que fijaría el strike.
  public boolean touchedBelow() {
    return lowest < outer.lower();
  }

  public boolean touchedAbove() {
    return highest > outer.upper();
  }
}
