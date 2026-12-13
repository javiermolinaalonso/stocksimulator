package com.simulator.domain.engine;

import com.simulator.domain.strategy.StrategyParameters;

/**
 * Modelo que admite regímenes ocultos. Su ausencia en un modelo es explícita en el tipo: el motor
 * nunca ignora en silencio unos regímenes que el modelo no sabe aplicar.
 */
public interface RegimeAwarePriceModel extends PriceModel {

  /** El proceso resultante sortea el régimen inicial con {@code random}, que es el del camino. */
  PriceProcess startPath(
      StrategyParameters parameters, MarketRegimeChain regimes, RandomProvider random);
}
