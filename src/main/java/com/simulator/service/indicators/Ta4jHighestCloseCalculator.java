package com.simulator.service.indicators;

import com.simulator.domain.indicator.HighestCloseCalculator;
import com.simulator.domain.model.Candle;
import java.util.ArrayList;
import java.util.List;
import org.ta4j.core.Indicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.helpers.HighestValueIndicator;
import org.ta4j.core.num.Num;

public final class Ta4jHighestCloseCalculator implements HighestCloseCalculator {

  @Override
  public List<Double> highestClose(List<Candle> candles, int window) {
    if (window <= 0) {
      throw new IllegalArgumentException("window must be positive: " + window);
    }
    // TA4j ya incluye la vela i y da máximos parciales al inicio, justo lo que pide el puerto.
    Indicator<Num> highest =
        new HighestValueIndicator(new ClosePriceIndicator(Ta4jBarSeries.of(candles)), window);
    List<Double> values = new ArrayList<>(candles.size());
    for (int i = 0; i < candles.size(); i++) {
      values.add(highest.getValue(i).doubleValue());
    }
    return List.copyOf(values);
  }
}
