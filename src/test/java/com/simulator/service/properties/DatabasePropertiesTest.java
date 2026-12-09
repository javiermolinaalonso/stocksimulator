package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class DatabasePropertiesTest {

  private static final String PREFIX = "simulator.database";

  private static DatabaseProperties bind(Map<String, String> values) {
    return new Binder(new MapConfigurationPropertySource(values))
        .bindOrCreate(PREFIX, DatabaseProperties.class);
  }

  @Test
  void defaults_to_the_data_folder() {
    assertThat(bind(Map.of()).file()).isEqualTo(Path.of("./data/simulator.db").normalize());
  }

  @Test
  void binds_a_configured_file() {
    DatabaseProperties properties = bind(Map.of(PREFIX + ".file", "target/test-data/x.db"));

    assertThat(properties.file()).isEqualTo(Path.of("target/test-data/x.db"));
  }

  @Test
  void rejects_a_missing_file() {
    assertThatThrownBy(() -> new DatabaseProperties(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("file");
  }
}
