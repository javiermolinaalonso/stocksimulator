package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PriceModelSettingsTest {

  @Test
  void rejects_a_null_model_id() {
    assertThatThrownBy(() -> new PriceModelSettings(null, Map.of()))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  "})
  void rejects_a_blank_model_id(String id) {
    assertThatThrownBy(() -> new PriceModelSettings(id, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_parameters() {
    assertThatThrownBy(() -> new PriceModelSettings("gbm", null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void copies_the_parameters_so_later_changes_do_not_leak_in() {
    Map<String, String> original = new HashMap<>(Map.of("annualDrift", "0.08"));
    PriceModelSettings settings = new PriceModelSettings("gbm", original);

    original.put("annualDrift", "0.5");

    assertThat(settings.parameters()).containsExactly(Map.entry("annualDrift", "0.08"));
    assertThatThrownBy(() -> settings.parameters().put("x", "1"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void two_argument_settings_carry_no_asset_profile() {
    assertThat(new PriceModelSettings("gbm", Map.of()).assetProfile()).isEmpty();
  }

  @Test
  void with_asset_profile_keeps_model_and_parameters() {
    PriceModelSettings base = new PriceModelSettings("gbm", Map.of("annualDrift", "0.08"));

    PriceModelSettings tagged = base.withAssetProfile("large-cap");

    assertThat(tagged.modelId()).isEqualTo("gbm");
    assertThat(tagged.parameters()).isEqualTo(base.parameters());
    assertThat(tagged.assetProfile()).contains("large-cap");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " "})
  void rejects_a_blank_asset_profile(String profile) {
    assertThatThrownBy(() -> new PriceModelSettings("gbm", Map.of(), profile))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void equality_includes_the_asset_profile() {
    PriceModelSettings plain = new PriceModelSettings("gbm", Map.of("a", "1"));

    assertThat(plain).isNotEqualTo(plain.withAssetProfile("large-cap"));
    assertThat(plain.withAssetProfile("large-cap"))
        .isEqualTo(new PriceModelSettings("gbm", Map.of("a", "1"), "large-cap"))
        .hasSameHashCodeAs(new PriceModelSettings("gbm", Map.of("a", "1"), "large-cap"));
  }

  @Test
  void settings_with_the_same_content_are_equal() {
    assertThat(new PriceModelSettings("gbm", Map.of("a", "1")))
        .isEqualTo(new PriceModelSettings("gbm", new HashMap<>(Map.of("a", "1"))))
        .hasSameHashCodeAs(new PriceModelSettings("gbm", Map.of("a", "1")));
  }
}
