package com.simulator.domain.indicator;

import com.simulator.domain.model.Candle;
import java.util.List;

/**
 * Canal de precios: en el índice i, {@code UPPER} es el máximo de {@code high} y {@code LOWER} el
 * mínimo de {@code low} de las velas {@code [i − window, i − 1]}, sin incluir i para que la línea
 * sea exactamente el umbral con el que se compara el cierre de i, y {@code null} en los índices
 * menores que {@code window}.
 */
@FunctionalInterface
public interface PriceChannelCalculator {

  List<Double> channel(List<Candle> candles, ChannelBound bound, int window);
}
