package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.EquitySurfaceProfile;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class CalibrationPropertiesTest {

  private static final String PREFIX = "simulator.calibration";

  private static CalibrationProperties bind(Map<String, String> values) {
    return new Binder(new MapConfigurationPropertySource(values))
        .bindOrCreate(PREFIX, CalibrationProperties.class);
  }

  private static CalibrationProperties.Grid defaultGrid() {
    return new CalibrationProperties(null, null, null).grid();
  }

  private static CalibrationProperties withGrid(
      List<Double> premiums, List<Double> speeds, List<Double> minSkews, List<Double> maxSkews) {
    return new CalibrationProperties(
        null, null, new CalibrationProperties.Grid(premiums, speeds, minSkews, maxSkews));
  }

  @Test
  void defaults() {
    CalibrationProperties properties = new CalibrationProperties(null, null, null);

    assertThat(properties.fitSymbols()).containsExactly("SPY", "XLF");
    assertThat(properties.maxRelativeSpread()).isEqualTo(0.25);
    assertThat(properties.grid().volatilityRiskPremiums())
        .containsExactly(0.0, 0.01, 0.02, 0.03, 0.04);
    assertThat(properties.grid().meanReversionSpeeds()).containsExactly(1.0, 2.0, 3.0, 5.0, 8.0);
    assertThat(properties.grid().minSkews()).containsExactly(0.0, 0.1, 0.2);
    assertThat(properties.grid().maxSkews()).containsExactly(0.2, 0.3, 0.45, 0.6);
  }

  @Test
  void default_grid_contains_the_current_standard_profile() {
    EquitySurfaceProfile standard = EquitySurfaceProfile.standard();
    CalibrationProperties.Grid grid = defaultGrid();

    assertThat(grid.volatilityRiskPremiums()).contains(standard.volatilityRiskPremium());
    assertThat(grid.meanReversionSpeeds()).contains(standard.meanReversionSpeed());
    assertThat(grid.minSkews()).contains(standard.minSkew());
    assertThat(grid.maxSkews()).contains(standard.maxSkew());
  }

  @Test
  void grid_has_no_dividend_list() {
    assertThat(CalibrationProperties.Grid.class.getRecordComponents())
        .extracting(component -> component.getName())
        .containsExactly("volatilityRiskPremiums", "meanReversionSpeeds", "minSkews", "maxSkews");
  }

  @Test
  void binds_overrides() {
    CalibrationProperties properties =
        bind(
            Map.of(
                PREFIX + ".fit-symbols", "SPY",
                PREFIX + ".max-relative-spread", "0.4",
                PREFIX + ".grid.max-skews", "0.3,0.5"));

    CalibrationProperties.Grid defaults = defaultGrid();
    assertThat(properties.fitSymbols()).containsExactly("SPY");
    assertThat(properties.maxRelativeSpread()).isEqualTo(0.4);
    assertThat(properties.grid().maxSkews()).containsExactly(0.3, 0.5);
    assertThat(properties.grid().volatilityRiskPremiums())
        .isEqualTo(defaults.volatilityRiskPremiums());
    assertThat(properties.grid().meanReversionSpeeds()).isEqualTo(defaults.meanReversionSpeeds());
    assertThat(properties.grid().minSkews()).isEqualTo(defaults.minSkews());
  }

  @Test
  void binds_the_defaults_when_nothing_is_configured() {
    assertThat(bind(Map.of())).isEqualTo(new CalibrationProperties(null, null, null));
  }

  static Stream<Arguments> invalidConfigurations() {
    CalibrationProperties.Grid base = defaultGrid();
    return Stream.of(
        Arguments.of("zero spread", (Runnable) () -> new CalibrationProperties(null, 0.0, null)),
        Arguments.of(
            "negative spread", (Runnable) () -> new CalibrationProperties(null, -0.1, null)),
        Arguments.of(
            "NaN spread", (Runnable) () -> new CalibrationProperties(null, Double.NaN, null)),
        Arguments.of(
            "empty fit symbols", (Runnable) () -> new CalibrationProperties(List.of(), null, null)),
        Arguments.of(
            "empty premium list",
            (Runnable)
                () ->
                    withGrid(
                        List.of(), base.meanReversionSpeeds(), base.minSkews(), base.maxSkews())),
        Arguments.of(
            "zero kappa",
            (Runnable)
                () ->
                    withGrid(
                        base.volatilityRiskPremiums(),
                        List.of(1.0, 0.0),
                        base.minSkews(),
                        base.maxSkews())));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidConfigurations")
  void invalid_values_fail_at_startup(String name, Runnable creation) {
    assertThatThrownBy(creation::run).isInstanceOf(IllegalArgumentException.class);
  }
}
