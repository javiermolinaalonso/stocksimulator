package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class TwelveDataPropertiesTest {

  private static final String PREFIX = "simulator.twelve-data";
  private static final URI DEFAULT_BASE_URL = URI.create("https://api.twelvedata.com");
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

  private static TwelveDataProperties bind(Map<String, String> values) {
    return new Binder(new MapConfigurationPropertySource(values))
        .bindOrCreate(PREFIX, TwelveDataProperties.class);
  }

  private static TwelveDataProperties withKey(String apiKey) {
    return new TwelveDataProperties(apiKey, DEFAULT_BASE_URL, DEFAULT_TIMEOUT);
  }

  @Test
  void binds_defaults_when_nothing_is_configured() {
    TwelveDataProperties properties = bind(Map.of());

    assertThat(properties.apiKey()).isEmpty();
    assertThat(properties.hasApiKey()).isFalse();
    assertThat(properties.baseUrl()).isEqualTo(DEFAULT_BASE_URL);
    assertThat(properties.timeout()).isEqualTo(DEFAULT_TIMEOUT);
  }

  @Test
  void binds_configured_values() {
    TwelveDataProperties properties =
        bind(
            Map.of(
                PREFIX + ".api-key", "test-key",
                PREFIX + ".base-url", "http://127.0.0.1:9",
                PREFIX + ".timeout", "2s"));

    assertThat(properties.apiKey()).isEqualTo("test-key");
    assertThat(properties.hasApiKey()).isTrue();
    assertThat(properties.baseUrl()).isEqualTo(URI.create("http://127.0.0.1:9"));
    assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(2));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   "})
  void missing_or_blank_key_means_no_key(String apiKey) {
    TwelveDataProperties properties = withKey(apiKey);

    assertThat(properties.apiKey()).isEmpty();
    assertThat(properties.hasApiKey()).isFalse();
  }

  @Test
  void strips_the_key() {
    assertThat(withKey(" test-key ").apiKey()).isEqualTo("test-key");
  }

  @Test
  void to_string_never_reveals_the_key() {
    String text = withKey("test-secret").toString();

    assertThat(text).doesNotContain("test-secret").contains("https://api.twelvedata.com");
  }

  @Test
  void rejects_a_missing_base_url() {
    assertThatThrownBy(() -> new TwelveDataProperties("test-key", null, DEFAULT_TIMEOUT))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("baseUrl");
  }

  @Test
  void rejects_a_missing_timeout() {
    assertThatThrownBy(() -> new TwelveDataProperties("test-key", DEFAULT_BASE_URL, null))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(longs = {0, -1})
  void rejects_a_non_positive_timeout(long seconds) {
    assertThatThrownBy(() ->
            new TwelveDataProperties("test-key", DEFAULT_BASE_URL, Duration.ofSeconds(seconds)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("timeout");
  }
}
