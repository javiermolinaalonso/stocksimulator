package com.simulator.domain.option;

/** Perfil único de superficie para cualquier acción, simulada o real. */
public record EquitySurfaceProfile(
    double volatilityRiskPremium,
    double meanReversionSpeed,
    double minSkew,
    double maxSkew,
    double dividendYield) {

  public EquitySurfaceProfile {
    VolatilitySurfaceParameters.requireNonNegative(
        volatilityRiskPremium, "La prima de riesgo de volatilidad");
    if (!(Double.isFinite(meanReversionSpeed) && meanReversionSpeed > 0)) {
      throw new IllegalArgumentException(
          "La velocidad de reversión debe ser finita y positiva: " + meanReversionSpeed);
    }
    VolatilitySurfaceParameters.requireNonNegative(minSkew, "El skew mínimo");
    if (!(Double.isFinite(maxSkew) && maxSkew >= minSkew)) {
      throw new IllegalArgumentException(
          "El skew máximo debe ser finito y no menor que el mínimo (" + minSkew + "): " + maxSkew);
    }
    VolatilitySurfaceParameters.requireNonNegative(dividendYield, "El dividendo continuo");
  }

  // Valores iniciales, se calibrarán con #60. La prima y κ son las del antiguo perfil large cap
  // (vida media de la reversión de unas 7 semanas); el máximo es el skew del índice global y el
  // mínimo 0 deja plana la sonrisa de una serie con caídas y subidas simétricas. El dividendo 0 es
  // el valor por defecto cuando la instantánea de mercado no trae el suyo.
  public static EquitySurfaceProfile standard() {
    return new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.0);
  }

  public VolatilitySurfaceParameters parametersFor(double semideviationRatio) {
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(semideviationRatio >= 0)) {
      throw new IllegalArgumentException(
          "El ratio de semidesviaciones debe ser no negativo: " + semideviationRatio);
    }
    double skew = Math.min(Math.max(semideviationRatio - 1.0, minSkew), maxSkew);
    return new VolatilitySurfaceParameters(volatilityRiskPremium, skew, meanReversionSpeed);
  }
}
