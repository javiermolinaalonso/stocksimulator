package com.simulator.service.properties;

import com.simulator.domain.option.EquitySurfaceProfile;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "simulator.options.surface")
public record OptionSurfaceProperties(
    Double volatilityRiskPremium,
    Double meanReversionSpeed,
    Double minSkew,
    Double maxSkew,
    Double dividendYield) {

  // Los valores por defecto viven solo en el dominio; aquí se heredan en vez de duplicarlos.
  // Construir el perfil hace que una configuración inválida falle al arrancar.
  public OptionSurfaceProperties {
    EquitySurfaceProfile standard = EquitySurfaceProfile.standard();
    if (volatilityRiskPremium == null) {
      volatilityRiskPremium = standard.volatilityRiskPremium();
    }
    if (meanReversionSpeed == null) {
      meanReversionSpeed = standard.meanReversionSpeed();
    }
    if (minSkew == null) {
      minSkew = standard.minSkew();
    }
    if (maxSkew == null) {
      maxSkew = standard.maxSkew();
    }
    if (dividendYield == null) {
      dividendYield = standard.dividendYield();
    }
    new EquitySurfaceProfile(
        volatilityRiskPremium, meanReversionSpeed, minSkew, maxSkew, dividendYield);
  }

  public EquitySurfaceProfile profile() {
    return new EquitySurfaceProfile(
        volatilityRiskPremium, meanReversionSpeed, minSkew, maxSkew, dividendYield);
  }
}
