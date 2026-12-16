package com.simulator.domain.calibration;

public enum MoneynessBucket {
  PUT_WING("puts OTM"),
  AT_THE_MONEY("ATM"),
  CALL_WING("calls OTM");

  // Banda fija en log-moneyness (no en desviaciones típicas) para que los tramos sean comparables
  // entre activos y fechas.
  public static final double ATM_LOG_MONEYNESS = 0.025;

  // ln(K) - ln(S) resta dos logaritmos de ~4,6 y pierde ~1e-15 de precisión: sin esta holgura un
  // strike exactamente en el borde de la banda caería fuera por redondeo.
  private static final double EDGE_TOLERANCE = 1e-12;

  private final String label;

  MoneynessBucket(String label) {
    this.label = label;
  }

  // El tramo se decide por el strike, no por el tipo: el ala baja es donde están las puts OTM (y
  // las calls ITM), y lo mismo en el ala alta.
  public static MoneynessBucket of(double spot, double strike) {
    requirePositiveFinite(spot, "spot");
    requirePositiveFinite(strike, "strike");
    double logMoneyness = Math.log(strike) - Math.log(spot);
    double halfBand = ATM_LOG_MONEYNESS + EDGE_TOLERANCE;
    if (logMoneyness < -halfBand) {
      return PUT_WING;
    }
    if (logMoneyness > halfBand) {
      return CALL_WING;
    }
    return AT_THE_MONEY;
  }

  public String label() {
    return label;
  }

  private static void requirePositiveFinite(double value, String name) {
    if (!(value > 0.0) || Double.isInfinite(value)) {
      throw new IllegalArgumentException(name + " must be positive and finite, was " + value);
    }
  }
}
