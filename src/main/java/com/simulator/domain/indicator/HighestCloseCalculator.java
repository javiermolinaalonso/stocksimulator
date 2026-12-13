package com.simulator.domain.indicator;

import com.simulator.domain.model.Candle;
import java.util.List;

/**
 * Máximo móvil del cierre: en el índice i, el mayor cierre de las velas {@code [max(0, i − window +
 * 1), i]}. Incluye la vela i, así que nunca hay {@code null} ni un máximo inferior al cierre
 * actual, y con menos de {@code window} velas usa las disponibles.
 */
@FunctionalInterface
public interface HighestCloseCalculator {

  List<Double> highestClose(List<Candle> candles, int window);
}
