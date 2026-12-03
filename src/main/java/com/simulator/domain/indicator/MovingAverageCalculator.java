package com.simulator.domain.indicator;

import com.simulator.domain.model.Candle;
import java.util.List;

/**
 * Media móvil sobre el cierre: un valor por vela y {@code null} en los índices menores que {@code
 * window − 1}, donde aún no hay sesiones suficientes.
 */
@FunctionalInterface
public interface MovingAverageCalculator {

  List<Double> movingAverage(List<Candle> candles, MovingAverageType type, int window);
}
