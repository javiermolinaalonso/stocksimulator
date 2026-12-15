package com.simulator.service.properties;

import com.simulator.domain.option.BlackScholes;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "simulator.options")
public record OptionChainProperties(Double riskFreeRate) {

  // El 4 % por defecto vive solo en el dominio; aquí se hereda en vez de duplicarlo.
  public OptionChainProperties {
    if (riskFreeRate == null) {
      riskFreeRate = BlackScholes.DEFAULT_RISK_FREE_RATE;
    }
    if (!Double.isFinite(riskFreeRate)) {
      throw new IllegalArgumentException("riskFreeRate must be finite");
    }
  }
}
