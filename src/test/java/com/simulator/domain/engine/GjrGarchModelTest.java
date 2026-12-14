package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.strategy.DecimalParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.support.FixedRandom;
import com.simulator.support.SequenceRandom;
import com.simulator.support.TestMarketRegimes;
import com.simulator.support.TestSimulations;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class GjrGarchModelTest {

  private static final String STABILITY =
      "Con estos valores la volatilidad no se estabiliza: α + β + γ/2 debe ser menor que 1";

  private final GjrGarchModel model = new GjrGarchModel();

  private StrategyParameters resolve(Map<String, String> raw) {
    return StrategyParameters.resolve(model.descriptor(), raw);
  }

  @Test
  void describes_the_model() {
    assertThat(model.descriptor().id()).isEqualTo("gjr-garch-t");
    assertThat(model.descriptor().name()).isEqualTo("GJR-GARCH (t de Student)");
    assertThat(model.descriptor().parameters())
        .containsExactly(
            new PercentParameter("annualDrift", "Deriva anual", 0.08, -1.0, 1.0),
            new PercentParameter("longRunVolatility", "Volatilidad a largo plazo", 0.25, 0.01, 2.0),
            new DecimalParameter("alpha", "α (reacción)", 0.05, 0.0, 1.0),
            new DecimalParameter("beta", "β (persistencia)", 0.88, 0.0, 1.0),
            new DecimalParameter("gamma", "γ (asimetría)", 0.06, 0.0, 1.0),
            new DecimalParameter("degreesOfFreedom", "ν (grados de libertad)", 7.0, 2.0, 100.0));
  }

  @Test
  void default_settings_hold_the_six_defaults() {
    assertThat(model.settings(Map.of()))
        .isEqualTo(
            new PriceModelSettings(
                "gjr-garch-t",
                Map.of(
                    "annualDrift", "0.08",
                    "longRunVolatility", "0.25",
                    "alpha", "0.05",
                    "beta", "0.88",
                    "gamma", "0.06",
                    "degreesOfFreedom", "7.0")));
  }

  @Test
  void profile_values_hold_the_six_parameters() {
    assertThat(model.settings(AssetProfiles.GLOBAL_INDEX).parameters())
        .isEqualTo(
            Map.of(
                "annualDrift", "0.07",
                "longRunVolatility", "0.15",
                "alpha", "0.03",
                "beta", "0.9",
                "gamma", "0.1",
                "degreesOfFreedom", "10.0"));
  }

  @Test
  void settings_from_a_profile_go_through_the_joint_validation() {
    AssetProfile unstable =
        new AssetProfile(
            "unstable", "Unstable", 0.08, 0.25, 0.10, 0.90, 0.10, 7, TestMarketRegimes.chain());

    assertThatThrownBy(() -> model.settings(unstable))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> {
              assertThat(e.parameter()).isEqualTo("beta");
              assertThat(e).hasMessage(STABILITY);
            });
  }

  static Stream<Arguments> rejectedSettings() {
    return Stream.of(
        Arguments.of(Map.of("beta", "0.95"), "beta", STABILITY),
        // Dan exactamente 1 en binario: el límite también se rechaza.
        Arguments.of(Map.of("alpha", "0.5", "beta", "0.5", "gamma", "0"), "beta", STABILITY),
        Arguments.of(Map.of("alpha", "0.25", "beta", "0.5", "gamma", "0.5"), "beta", STABILITY),
        Arguments.of(Map.of("alpha", "1"), "alpha", "Debe ser menor que 1"),
        Arguments.of(Map.of("beta", "1"), "beta", "Debe ser menor que 1"),
        Arguments.of(Map.of("gamma", "1"), "gamma", "Debe ser menor que 1"),
        Arguments.of(Map.of("degreesOfFreedom", "2"), "degreesOfFreedom", "Debe ser mayor que 2"),
        Arguments.of(
            Map.of("degreesOfFreedom", "1.9"), "degreesOfFreedom", "Debe estar entre 2 y 100"),
        // Los extremos abiertos se miran antes que la persistencia.
        Arguments.of(
            Map.of("alpha", "0.5", "beta", "0.6", "degreesOfFreedom", "2"),
            "degreesOfFreedom",
            "Debe ser mayor que 2"),
        Arguments.of(
            Map.of("longRunVolatility", "0.005"),
            "longRunVolatility",
            "Debe estar entre 1 % y 200 %"));
  }

  @ParameterizedTest
  @MethodSource("rejectedSettings")
  void rejects_invalid_values_on_the_right_parameter(
      Map<String, String> raw, String parameter, String message) {
    assertThatThrownBy(() -> model.settings(raw))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> {
              assertThat(e.parameter()).isEqualTo(parameter);
              assertThat(e).hasMessage(message);
            });
  }

  static Stream<Map<String, String>> acceptedSettings() {
    return Stream.of(
        // Persistencia 0,99995: casi el límite, pero estacionario.
        Map.of("alpha", "0.05", "beta", "0.9", "gamma", "0.0999"),
        Map.of("degreesOfFreedom", "2.0001"),
        Map.of("degreesOfFreedom", "100"));
  }

  @ParameterizedTest
  @MethodSource("acceptedSettings")
  void accepts_values_next_to_the_limits(Map<String, String> raw) {
    assertThatCode(() -> model.settings(raw)).doesNotThrowAnyException();
  }

  @Test
  void reference_volatility_is_the_long_run_volatility() {
    assertThat(model.referenceAnnualVolatility(resolve(Map.of()))).isEqualTo(0.25);
    assertThat(model.referenceAnnualVolatility(resolve(Map.of("longRunVolatility", "0.4"))))
        .isEqualTo(0.4);
  }

  @Test
  void starts_a_new_path_on_every_call() {
    StrategyParameters parameters = resolve(Map.of());

    assertThat(model.startPath(parameters)).isNotSameAs(model.startPath(parameters));
  }

  @Test
  void a_new_path_starts_at_the_long_run_volatility() {
    assertThat(model.startPath(resolve(Map.of())).dailyLogVolatility())
        .isCloseTo(
            0.25 / Math.sqrt(GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR), within(1e-12));
  }

  private static final double H0 = 0.25 * 0.25 / 252;
  private static final double PERSISTENCE = 0.05 + 0.88 + 0.06 / 2;
  private static final double F1 = 0.4;
  private static final double F2 = 0.6;
  private static final double Z = new StudentTInnovation(7).next(new FixedRandom(0.75, 0));

  // Con 0,5 la transición mantiene el régimen de cada fila; 0,75 dos veces da z = Z (positivo).
  private static RandomProvider scripted(double regimeUniform) {
    return new SequenceRandom(regimeUniform, 0.75, 0.75, 0.75, 0.75, 0.5);
  }

  @ParameterizedTest
  @CsvSource({"0.3, CALM_BULL", "0.7, SIDEWAYS", "0.95, VOLATILE_BEAR"})
  void a_regime_path_starts_at_the_profile_variance_with_the_drift_of_its_regime(
      double u, MarketRegime regime) {
    MarketRegimeChain chain = TestMarketRegimes.chain();
    RandomProvider random = scripted(u);
    PriceProcess path = model.startPath(resolve(Map.of()), chain, random);
    double drift = chain.regimeDrift(regime, 0.08, 0.25) / 252;

    assertThat(path.dailyLogVolatility()).isCloseTo(Math.sqrt(H0), within(1e-15));
    assertThat(path.logReturn(F1, random))
        .isCloseTo(F1 * (drift - H0 / 2) + Math.sqrt(H0 * F1) * Z, within(1e-15));
  }

  @ParameterizedTest
  @CsvSource({"0.3, CALM_BULL", "0.7, SIDEWAYS", "0.95, VOLATILE_BEAR"})
  void a_regime_session_moves_the_variance_with_the_omega_of_its_regime(
      double u, MarketRegime regime) {
    MarketRegimeChain chain = TestMarketRegimes.chain();
    RandomProvider random = scripted(u);
    PriceProcess path = model.startPath(resolve(Map.of()), chain, random);
    double shock = Math.sqrt(H0) * (Math.sqrt(F1) + Math.sqrt(F2)) * Z;
    double omega = Math.pow(chain.regimeVolatility(regime, 0.25), 2) / 252 * (1 - PERSISTENCE);

    path.logReturn(F1, random);
    path.logReturn(F2, random);
    path.endSession();

    double expected = omega + 0.05 * shock * shock + 0.88 * H0;
    assertThat(Math.pow(path.dailyLogVolatility(), 2)).isCloseTo(expected, withinPercentage(1e-10));
  }

  @Test
  void each_regime_path_has_its_own_variance() {
    StrategyParameters parameters = resolve(Map.of());
    MarketRegimeChain chain = TestMarketRegimes.chain();
    RandomProvider random = new SeededRandomProvider(1);
    PriceProcess first = model.startPath(parameters, chain, random);
    PriceProcess second = model.startPath(parameters, chain, random);
    double before = second.dailyLogVolatility();

    first.logReturn(1.0, random);
    first.endSession();

    assertThat(first).isNotSameAs(second);
    assertThat(second.dailyLogVolatility()).isEqualTo(before);
    assertThat(first.dailyLogVolatility()).isNotEqualTo(before);
  }

  @Test
  void simulation_is_deterministic_and_each_path_is_reproducible() {
    SimulationEngine engine = TestSimulations.engine();
    SimulationConfig config = TestSimulations.config(3, 250, TestSimulations.gjr(Map.of()));

    SimulationResult first = engine.simulate(TestSimulations.ID, config);

    assertThat(engine.simulate(TestSimulations.ID, config)).isEqualTo(first);
    IntStream.range(0, 3)
        .forEach(i -> assertThat(engine.simulatePath(config, i)).isEqualTo(first.paths().get(i)));
  }
}
