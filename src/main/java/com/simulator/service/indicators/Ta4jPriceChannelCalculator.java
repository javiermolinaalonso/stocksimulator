package com.simulator.service.indicators;

import com.simulator.domain.indicator.ChannelBound;
import com.simulator.domain.indicator.PriceChannelCalculator;
import com.simulator.domain.model.Candle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.ta4j.core.BarSeries;
import org.ta4j.core.Indicator;
import org.ta4j.core.indicators.helpers.HighPriceIndicator;
import org.ta4j.core.indicators.helpers.HighestValueIndicator;
import org.ta4j.core.indicators.helpers.LowPriceIndicator;
import org.ta4j.core.indicators.helpers.LowestValueIndicator;
import org.ta4j.core.num.Num;

public final class Ta4jPriceChannelCalculator implements PriceChannelCalculator {

  @Override
  public List<Double> channel(List<Candle> candles, ChannelBound bound, int window) {
    if (window <= 0) {
      throw new IllegalArgumentException("window must be positive: " + window);
    }
    Indicator<Num> extreme = extreme(Ta4jBarSeries.of(candles), bound, window);
    List<Double> values = new ArrayList<>(Collections.nCopies(candles.size(), null));
    // TA4j incluye la vela i y da extremos parciales al inicio; el puerto pide [i − n, i − 1].
    for (int i = window; i < candles.size(); i++) {
      values.set(i, extreme.getValue(i - 1).doubleValue());
    }
    return Collections.unmodifiableList(values);
  }

  private static Indicator<Num> extreme(BarSeries series, ChannelBound bound, int window) {
    return switch (bound) {
      case UPPER -> new HighestValueIndicator(new HighPriceIndicator(series), window);
      case LOWER -> new LowestValueIndicator(new LowPriceIndicator(series), window);
    };
  }
}
