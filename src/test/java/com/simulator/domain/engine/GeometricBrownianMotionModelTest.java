package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.support.FixedRandom;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GeometricBrownianMotionModelTest {

  private final GeometricBrownianMotionModel model = new GeometricBrownianMotionModel();

  private StrategyParameters resolve(Map<String, String> raw) {
    return StrategyParameters.resolve(model.descriptor(), raw);
  }

  @Test
  void describes_the_model_with_drift_and_volatility_percent_parameters() {
    assertThat(model.descriptor().id()).isEqualTo("gbm");
    assertThat(model.descriptor().name()).isEqualTo("Browniano geométrico");
    assertThat(model.descriptor().parameters())
        .containsExactly(
            new PercentParameter("annualDrift", "Deriva anual", 0.08, -1.0, 1.0),
            new PercentParameter("annualVolatility", "Volatilidad anual", 0.25, 0.0, 2.0));
  }

  @Test
  void default_path_matches_the_brownian_motion_used_so_far() {
    PriceProcess path = model.startPath(resolve(Map.of()));
    GeometricBrownianMotion legacy = new GeometricBrownianMotion(0.08, 0.25);

    assertThat(path.logReturn(0.35, new FixedRandom(0.7)))
        .isEqualTo(legacy.logReturn(0.35, new FixedRandom(0.7)));
    assertThat(path.logReturn(0.65, new FixedRandom(0.7)))
        .isEqualTo(legacy.logReturn(0.65, new FixedRandom(0.7)));
    assertThat(path.dailyLogVolatility()).isEqualTo(legacy.dailyLogVolatility());
  }

  @Test
  void starts_a_new_path_on_every_call() {
    StrategyParameters parameters = resolve(Map.of());

    assertThat(model.startPath(parameters)).isNotSameAs(model.startPath(parameters));
  }

  @Test
  void reference_volatility_is_the_default_volatility() {
    assertThat(model.referenceAnnualVolatility(resolve(Map.of()))).isEqualTo(0.25);
  }

  @Test
  void reference_volatility_is_the_resolved_volatility() {
    assertThat(model.referenceAnnualVolatility(resolve(Map.of("annualVolatility", "0.4"))))
        .isEqualTo(0.4);
  }

  @Test
  void profile_values_hold_drift_and_volatility() {
    Map<String, String> expected = Map.of("annualDrift", "0.1", "annualVolatility", "0.4");

    assertThat(model.profileValues(AssetProfiles.SMALL_CAP)).isEqualTo(expected);
    assertThat(model.settings(AssetProfiles.SMALL_CAP))
        .isEqualTo(new PriceModelSettings("gbm", expected));
  }

  @Test
  void settings_hold_every_parameter_as_canonical_text() {
    assertThat(model.settings(0.08, 0.25))
        .isEqualTo(
            new PriceModelSettings(
                "gbm", Map.of("annualDrift", "0.08", "annualVolatility", "0.25")));
  }

  @Test
  void settings_round_trip_bit_by_bit() {
    StrategyParameters parameters = resolve(model.settings(0.07, 0.3).parameters());

    assertThat(parameters.decimal("annualDrift")).isEqualTo(0.07);
    assertThat(parameters.decimal("annualVolatility")).isEqualTo(0.3);
  }

  @Test
  void settings_reject_a_non_finite_drift() {
    assertThatThrownBy(() -> model.settings(Double.NaN, 0.2))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("annualDrift"));
  }

  @Test
  void settings_reject_a_negative_volatility() {
    assertThatThrownBy(() -> model.settings(0.0, -0.1))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("annualVolatility"));
  }
}
