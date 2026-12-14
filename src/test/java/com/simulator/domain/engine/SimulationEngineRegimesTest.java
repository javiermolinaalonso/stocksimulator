package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.support.FixedRandom;
import com.simulator.support.StatefulPriceModel;
import com.simulator.support.TestSimulations;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationEngineRegimesTest {

  private static final PriceModels MODELS = PriceModels.standard();
  private static final GeometricBrownianMotionModel GBM = new GeometricBrownianMotionModel();

  private static PriceModelSettings profileSettings(double drift, double volatility) {
    return MODELS.settings(
        "gbm",
        Map.of(
            "annualDrift", String.valueOf(drift), "annualVolatility", String.valueOf(volatility)));
  }

  private static List<SimulatedPath> simulate(PriceModelSettings settings, int paths, int days) {
    return TestSimulations.engine()
        .simulate(TestSimulations.ID, TestSimulations.config(paths, days, settings))
        .paths();
  }

  @ParameterizedTest
  @ValueSource(strings = {"gbm", "gjr-garch-t"})
  void profile_settings_are_deterministic(String modelId) {
    PriceModelSettings settings =
        MODELS.settings(
            modelId, MODELS.find(modelId).settings(AssetProfiles.SMALL_CAP).parameters());
    SimulationConfig config = TestSimulations.config(3, 252, settings);
    SimulationEngine engine = TestSimulations.engine();

    List<SimulatedPath> first = engine.simulate(TestSimulations.ID, config).paths();
    List<SimulatedPath> second = engine.simulate(TestSimulations.ID, config).paths();

    assertThat(config.model().assetProfile()).contains("small-cap");
    assertThat(second).isEqualTo(first);
    for (int i = 0; i < 3; i++) {
      assertThat(engine.simulatePath(config, i)).isEqualTo(first.get(i));
    }
  }

  @Test
  void profile_settings_switch_on_regimes() {
    PriceModelSettings withProfile = profileSettings(0.08, 0.25);
    PriceModelSettings explicit = GBM.settings(0.08, 0.25);

    assertThat(withProfile.assetProfile()).contains("large-cap");
    assertThat(explicit.assetProfile()).isEmpty();
    assertThat(simulate(withProfile, 1, 5).getFirst().candles().getFirst())
        .isNotEqualTo(simulate(explicit, 1, 5).getFirst().candles().getFirst());
  }

  @ParameterizedTest
  @MethodSource("editedSettings")
  void explicit_settings_keep_the_plain_model(String modelId, Map<String, String> raw) {
    PriceModelSettings fromCatalog = MODELS.settings(modelId, raw);

    assertThat(fromCatalog.assetProfile()).isEmpty();
    assertThat(simulate(fromCatalog, 3, 50))
        .isEqualTo(simulate(MODELS.find(modelId).settings(raw), 3, 50));
  }

  static Stream<Arguments> editedSettings() {
    return Stream.of(
        Arguments.of("gbm", Map.of("annualDrift", "0.08", "annualVolatility", "0.3")),
        Arguments.of("gjr-garch-t", Map.of("beta", "0.87")));
  }

  // Con esos u el régimen inicial es el esperado y ninguna fila de la cadena lo abandona.
  @ParameterizedTest
  @CsvSource({"0.3, CALM_BULL", "0.7, SIDEWAYS", "0.95, VOLATILE_BEAR"})
  void each_regime_drives_the_path_with_its_own_drift(double uniform, MarketRegime regime) {
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            seed -> new FixedRandom(uniform, 0.0),
            MODELS);
    MarketRegimeChain chain = AssetProfiles.LARGE_CAP.regimes();
    double expected =
        (chain.regimeDrift(regime, 0.08, 0.25)
                - 0.5 * Math.pow(chain.regimeVolatility(regime, 0.25), 2))
            / 252;

    List<Candle> candles =
        engine
            .simulate(
                TestSimulations.ID, TestSimulations.config(1, 20, profileSettings(0.08, 0.25)))
            .paths()
            .getFirst()
            .candles();

    double previous = 100.0;
    for (Candle candle : candles) {
      assertThat(Math.log(candle.close() / previous)).isCloseTo(expected, within(1e-12));
      assertThat(candle.low()).isLessThanOrEqualTo(Math.min(candle.open(), candle.close()));
      assertThat(candle.high()).isGreaterThanOrEqualTo(Math.max(candle.open(), candle.close()));
      assertThat(candle.volume()).isGreaterThanOrEqualTo(0);
      previous = candle.close();
    }
  }

  @Test
  void rejects_settings_tagged_for_a_model_without_regimes() {
    PriceModelSettings tagged =
        new PriceModelSettings(StatefulPriceModel.ID, Map.of(), "large-cap");
    SimulationConfig config = TestSimulations.config(1, 5, tagged);
    SimulationEngine engine =
        new SimulationEngine(
            TradingCalendar.weekdays(),
            new BrownianBridgeIntradayGenerator(),
            SeededRandomProvider::new,
            new PriceModels(List.of(new StatefulPriceModel()), AssetProfiles.standard().all()));

    assertThatThrownBy(() -> engine.simulate(TestSimulations.ID, config))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> engine.simulatePath(config, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_settings_tagged_with_an_unknown_profile() {
    PriceModelSettings tagged =
        new PriceModelSettings("gbm", GBM.settings(0.08, 0.25).parameters(), "nope");
    SimulationConfig config = TestSimulations.config(1, 5, tagged);

    assertThatThrownBy(() -> TestSimulations.engine().simulate(TestSimulations.ID, config))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void gjr_garch_profile_settings_switch_on_regimes() {
    PriceModelSettings fromCatalog = MODELS.settings("gjr-garch-t", Map.of());
    PriceModelSettings explicit = TestSimulations.gjr(Map.of());

    assertThat(fromCatalog)
        .isEqualTo(new PriceModelSettings("gjr-garch-t", explicit.parameters(), "large-cap"));
    assertThat(simulate(fromCatalog, 1, 5).getFirst().candles().getFirst())
        .isNotEqualTo(simulate(explicit, 1, 5).getFirst().candles().getFirst());
    assertThatCode(() -> simulate(fromCatalog, 2, 100)).doesNotThrowAnyException();
    assertThatCode(() ->
            TestSimulations.engine().simulatePath(TestSimulations.config(2, 100, fromCatalog), 1))
        .doesNotThrowAnyException();
  }
}
