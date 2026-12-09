package com.simulator.service.properties;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "simulator.twelve-data")
public record TwelveDataProperties(
    String apiKey,
    @DefaultValue("https://api.twelvedata.com") URI baseUrl,
    @DefaultValue("10s") Duration timeout) {

  public TwelveDataProperties {
    apiKey = apiKey == null ? "" : apiKey.strip();
    Objects.requireNonNull(baseUrl, "baseUrl must not be null");
    Objects.requireNonNull(timeout, "timeout must not be null");
    if (!timeout.isPositive()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
  }

  public boolean hasApiKey() {
    return !apiKey.isEmpty();
  }

  // El toString de un record imprime todos sus componentes y la clave no puede acabar en un log.
  @Override
  public String toString() {
    return "TwelveDataProperties[apiKey=%s, baseUrl=%s, timeout=%s]"
        .formatted(hasApiKey() ? "<set>" : "<unset>", baseUrl, timeout);
  }
}
