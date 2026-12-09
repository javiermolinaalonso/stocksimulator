package com.simulator.service.properties;

import java.nio.file.Path;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "simulator.database")
public record DatabaseProperties(@DefaultValue("./data/simulator.db") Path file) {

  public DatabaseProperties {
    Objects.requireNonNull(file, "file must not be null");
  }
}
