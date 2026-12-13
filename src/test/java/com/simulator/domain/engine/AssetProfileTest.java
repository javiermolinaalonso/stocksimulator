package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.support.TestMarketRegimes;
import org.junit.jupiter.api.Test;

class AssetProfileTest {

  @Test
  void accepts_a_profile_with_id_and_name() {
    assertThatCode(() ->
            new AssetProfile(
                "id", "Name", 0.08, 0.25, 0.05, 0.88, 0.06, 7, TestMarketRegimes.chain()))
        .doesNotThrowAnyException();
  }

  @Test
  void rejects_a_blank_id() {
    assertThatThrownBy(() ->
            new AssetProfile(
                " ", "Name", 0.08, 0.25, 0.05, 0.88, 0.06, 7, TestMarketRegimes.chain()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_a_blank_name() {
    assertThatThrownBy(() ->
            new AssetProfile("id", "", 0.08, 0.25, 0.05, 0.88, 0.06, 7, TestMarketRegimes.chain()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_a_null_id() {
    assertThatThrownBy(() ->
            new AssetProfile(
                null, "Name", 0.08, 0.25, 0.05, 0.88, 0.06, 7, TestMarketRegimes.chain()))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_a_null_name() {
    assertThatThrownBy(() ->
            new AssetProfile(
                "id", null, 0.08, 0.25, 0.05, 0.88, 0.06, 7, TestMarketRegimes.chain()))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_null_regimes() {
    assertThatThrownBy(() -> new AssetProfile("id", "Name", 0.08, 0.25, 0.05, 0.88, 0.06, 7, null))
        .isInstanceOf(NullPointerException.class);
  }
}
