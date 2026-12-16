package com.simulator.service.properties;

import com.simulator.domain.calibration.CalibrationGrid;
import com.simulator.domain.calibration.ContractScreen;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "simulator.calibration")
public record CalibrationProperties(List<String> fitSymbols, Double maxRelativeSpread, Grid grid) {

  private static final List<String> DEFAULT_FIT_SYMBOLS = List.of("SPY", "XLF");
  private static final double DEFAULT_MAX_RELATIVE_SPREAD = 0.25;

  // Construir el filtro y la rejilla aquí hace que una configuración inválida falle al arrancar.
  public CalibrationProperties {
    if (fitSymbols == null) {
      fitSymbols = DEFAULT_FIT_SYMBOLS;
    }
    if (fitSymbols.isEmpty()) {
      throw new IllegalArgumentException("fitSymbols necesita al menos un símbolo");
    }
    fitSymbols = List.copyOf(fitSymbols);
    if (maxRelativeSpread == null) {
      maxRelativeSpread = DEFAULT_MAX_RELATIVE_SPREAD;
    }
    if (grid == null) {
      grid = new Grid(null, null, null, null);
    }
    new ContractScreen(maxRelativeSpread);
  }

  public ContractScreen screen() {
    return new ContractScreen(maxRelativeSpread);
  }

  // Sin lista de dividendos: q sale de la instantánea de mercado y no se calibra. La rejilla por
  // defecto contiene el perfil estándar (prima 0.02, κ 5, skew mínimo 0 y máximo 0.30).
  public record Grid(
      List<Double> volatilityRiskPremiums,
      List<Double> meanReversionSpeeds,
      List<Double> minSkews,
      List<Double> maxSkews) {

    public Grid {
      if (volatilityRiskPremiums == null) {
        volatilityRiskPremiums = List.of(0.0, 0.01, 0.02, 0.03, 0.04);
      }
      if (meanReversionSpeeds == null) {
        meanReversionSpeeds = List.of(1.0, 2.0, 3.0, 5.0, 8.0);
      }
      if (minSkews == null) {
        minSkews = List.of(0.0, 0.1, 0.2);
      }
      if (maxSkews == null) {
        maxSkews = List.of(0.2, 0.3, 0.45, 0.6);
      }
      new CalibrationGrid(volatilityRiskPremiums, meanReversionSpeeds, minSkews, maxSkews);
    }

    public CalibrationGrid toCalibrationGrid() {
      return new CalibrationGrid(volatilityRiskPremiums, meanReversionSpeeds, minSkews, maxSkews);
    }
  }
}
