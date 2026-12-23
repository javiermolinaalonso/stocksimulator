package com.simulator.domain.strategy;

/**
 * {@code SAME_CLOSE} solo es legítimo si la decisión no usa precios de esa sesión; si los usa, mira
 * al futuro.
 */
public enum SignalExecution {
  NEXT_OPEN,
  SAME_CLOSE
}
