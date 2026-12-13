package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.support.FixedRandom;
import com.simulator.support.TestMarketRegimes;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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
  void brownian_motion_admits_regimes_and_gjr_garch_does_not_yet() {
    assertThat(model).isInstanceOf(RegimeAwarePriceModel.class);
    assertThat(new GjrGarchModel()).isNotInstanceOf(RegimeAwarePriceModel.class);
  }

  @ParameterizedTest(name = "u = {0} starts in {1}")
  @CsvSource({"0.3, CALM_BULL", "0.7, SIDEWAYS", "0.95, VOLATILE_BEAR"})
  void a_regime_path_uses_the_drift_and_volatility_of_its_regime(double u, MarketRegime regime) {
    MarketRegimeChain chain = TestMarketRegimes.chain();
    RandomProvider random = new FixedRandom(u, 0.0);
    PriceProcess path = model.startPath(resolve(Map.of()), chain, random);
    double volatility = chain.regimeVolatility(regime, 0.25);
    double expectedReturn =
        (chain.regimeDrift(regime, 0.08, 0.25) - 0.5 * volatility * volatility) / 252;

    assertThat(path.dailyLogVolatility()).isCloseTo(volatility / Math.sqrt(252), within(1e-15));
    assertThat(path.logReturn(1.0, random)).isCloseTo(expectedReturn, within(1e-15));

    path.endSession();

    assertThat(path.dailyLogVolatility()).isCloseTo(volatility / Math.sqrt(252), within(1e-15));
    assertThat(path.logReturn(1.0, random)).isCloseTo(expectedReturn, within(1e-15));
  }

  @ParameterizedTest(name = "u = {0}")
  @ValueSource(doubles = {0.3, 0.7, 0.95})
  void without_volatility_every_regime_follows_the_drift(double u) {
    PriceProcess path =
        model.startPath(
            resolve(Map.of("annualVolatility", "0.0")),
            TestMarketRegimes.chain(),
            new FixedRandom(u, 1.0));

    assertThat(path.dailyLogVolatility()).isZero();
    assertThat(path.logReturn(1.0, new FixedRandom(u, 1.0))).isCloseTo(0.08 / 252, within(1e-15));
  }

  @Test
  void a_path_without_regimes_repeats_the_legacy_returns_bit_by_bit() {
    PriceProcess path = model.startPath(resolve(Map.of()));
    GeometricBrownianMotion legacy = new GeometricBrownianMotion(0.08, 0.25);
    SeededRandomProvider pathRandom = new SeededRandomProvider(42);
    SeededRandomProvider legacyRandom = new SeededRandomProvider(42);

    for (int i = 0; i < 100; i++) {
      assertThat(path.logReturn(1.0, pathRandom)).isEqualTo(legacy.logReturn(1.0, legacyRandom));
      path.endSession();
    }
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
