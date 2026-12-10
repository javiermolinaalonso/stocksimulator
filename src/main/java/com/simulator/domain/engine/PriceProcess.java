package com.simulator.domain.engine;

/**
 * Estado de un único camino. Puede tener memoria (volatilidad de ayer, régimen actual), así que el
 * motor crea una instancia por camino y nunca la comparte.
 */
public interface PriceProcess {

  double logReturn(double dayFraction, RandomProvider random);

  double dailyLogVolatility();
}
