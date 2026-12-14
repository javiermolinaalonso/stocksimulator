package com.simulator.domain.engine;

/**
 * Valores en bruto de un régimen tal como se escriben en la tabla de perfiles. La cadena los
 * normaliza para conservar la deriva y la varianza del perfil, así que {@code volatilityLevel} solo
 * importa en proporción a los demás y {@code driftTilt} está en unidades de la volatilidad del
 * perfil.
 */
public record RegimeSpec(int meanDurationSessions, double volatilityLevel, double driftTilt) {

  public RegimeSpec {
    if (meanDurationSessions < 1) {
      throw new IllegalArgumentException("meanDurationSessions must be at least 1");
    }
    if (!(volatilityLevel > 0 && Double.isFinite(volatilityLevel))) {
      throw new IllegalArgumentException("volatilityLevel must be positive and finite");
    }
    if (!Double.isFinite(driftTilt)) {
      throw new IllegalArgumentException("driftTilt must be finite");
    }
  }
}
