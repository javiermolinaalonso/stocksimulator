package com.simulator.service.indicators;

import com.simulator.domain.indicator.MovingAverageCalculator;
import com.simulator.domain.indicator.MovingAverageType;
import com.simulator.domain.model.Candle;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.Indicator;
import org.ta4j.core.indicators.averages.EWMAIndicator;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.num.DoubleNumFactory;
import org.ta4j.core.num.Num;

public final class Ta4jMovingAverageCalculator implements MovingAverageCalculator {

  private static final Duration SESSION = Duration.ofDays(1);

  @Override
  public List<Double> movingAverage(List<Candle> candles, MovingAverageType type, int window) {
    if (window <= 0) {
      throw new IllegalArgumentException("window must be positive: " + window);
    }
    Indicator<Num> average = average(new ClosePriceIndicator(toBarSeries(candles)), type, window);
    List<Double> values = new ArrayList<>(Collections.nCopies(candles.size(), null));
    // TA4j devuelve medias parciales antes de la vela n; la feature #1 dice que ahí no existen.
    for (int i = window - 1; i < candles.size(); i++) {
      values.set(i, average.getValue(i).doubleValue());
    }
    return Collections.unmodifiableList(values);
  }

  private static Indicator<Num> average(Indicator<Num> close, MovingAverageType type, int window) {
    return switch (type) {
      case SMA -> new SMAIndicator(close, window);
      case EMA -> exponential(close, window);
    };
  }

  // EMAIndicator de TA4j no se siembra con la SMA(n); EWMAIndicator sí (media de las n primeras en
  // la vela n − 1) y aplica prev + (1 − decayFactor)·(close − prev), así que decayFactor = 1 − α
  // con α = 2/(n + 1). Para n = 1, α = 1 y la EMA es el cierre, pero TA4j exige decayFactor > 0.
  private static Indicator<Num> exponential(Indicator<Num> close, int window) {
    if (window == 1) {
      return close;
    }
    return new EWMAIndicator(close, window, (window - 1.0) / (window + 1.0));
  }

  private static BarSeries toBarSeries(List<Candle> candles) {
    BarSeries series =
        new BaseBarSeriesBuilder().withNumFactory(DoubleNumFactory.getInstance()).build();
    for (Candle candle : candles) {
      series
          .barBuilder()
          .timePeriod(SESSION)
          .beginTime(candle.date().atStartOfDay(ZoneOffset.UTC).toInstant())
          .openPrice(candle.open())
          .highPrice(candle.high())
          .lowPrice(candle.low())
          .closePrice(candle.close())
          .volume(candle.volume())
          .add();
    }
    return series;
  }
}
