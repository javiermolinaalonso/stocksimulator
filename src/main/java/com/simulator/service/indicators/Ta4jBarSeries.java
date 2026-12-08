package com.simulator.service.indicators;

import com.simulator.domain.model.Candle;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.num.DoubleNumFactory;

final class Ta4jBarSeries {

  private static final Duration SESSION = Duration.ofDays(1);

  private Ta4jBarSeries() {}

  static BarSeries of(List<Candle> candles) {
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
