package com.simulator.domain.calibration;

import com.simulator.domain.option.EquitySurfaceProfile;
import java.util.ArrayList;
import java.util.List;

public record CalibrationGrid(
    List<Double> volatilityRiskPremiums,
    List<Double> meanReversionSpeeds,
    List<Double> minSkews,
    List<Double> maxSkews) {

  public CalibrationGrid {
    volatilityRiskPremiums = validated(volatilityRiskPremiums, "La prima de riesgo", false);
    meanReversionSpeeds = validated(meanReversionSpeeds, "La velocidad de reversión", true);
    minSkews = validated(minSkews, "El skew mínimo", false);
    maxSkews = validated(maxSkews, "El skew máximo", false);
  }

  // El orden de enumeración es contrato: ante un empate de error gana el primer perfil.
  public List<EquitySurfaceProfile> profiles(double defaultDividendYield) {
    List<EquitySurfaceProfile> profiles = new ArrayList<>();
    for (double premium : volatilityRiskPremiums) {
      for (double speed : meanReversionSpeeds) {
        for (double minSkew : minSkews) {
          for (double maxSkew : maxSkews) {
            if (minSkew <= maxSkew) {
              profiles.add(
                  new EquitySurfaceProfile(premium, speed, minSkew, maxSkew, defaultDividendYield));
            }
          }
        }
      }
    }
    return List.copyOf(profiles);
  }

  private static List<Double> validated(
      List<Double> values, String name, boolean strictlyPositive) {
    List<Double> copy = List.copyOf(values);
    if (copy.isEmpty()) {
      throw new IllegalArgumentException(name + " necesita al menos un valor en la rejilla");
    }
    for (double value : copy) {
      // La comparación con NaN es falsa, así que NaN cae en el rechazo sin tratarlo aparte.
      boolean valid = Double.isFinite(value) && (strictlyPositive ? value > 0 : value >= 0);
      if (!valid) {
        throw new IllegalArgumentException(
            name + " tiene un valor no válido en la rejilla: " + value);
      }
    }
    return copy;
  }
}
