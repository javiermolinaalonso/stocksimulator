package com.simulator.domain.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StrategyParametersTest {

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "ma-crossover",
          "Cruce de medias",
          List.of(
              new ChoiceParameter("maType", "Tipo de media", "SMA", List.of("SMA", "EMA")),
              new IntegerParameter("shortWindow", "Ventana corta", 7, 2, 200),
              new IntegerParameter("longWindow", "Ventana larga", 21, 3, 400)));

  private static final StrategyDescriptor PERCENT_DESCRIPTOR =
      new StrategyDescriptor(
          "model",
          "Modelo",
          List.of(
              new PercentParameter("annualDrift", "Deriva anual", 0.08, -1.0, 1.0),
              new IntegerParameter("window", "Ventana", 5, 1, 10)));

  private static final StrategyDescriptor DECIMAL_DESCRIPTOR =
      new StrategyDescriptor(
          "model",
          "Modelo",
          List.of(new DecimalParameter("alpha", "α (reacción)", 0.05, 0.0, 1.0)));

  @Test
  void resolves_decimal_parameter_default_and_given_value() {
    assertThat(StrategyParameters.resolve(DECIMAL_DESCRIPTOR, Map.of()).decimal("alpha"))
        .isEqualTo(0.05);
    assertThat(
            StrategyParameters.resolve(DECIMAL_DESCRIPTOR, Map.of("alpha", "0.2")).decimal("alpha"))
        .isEqualTo(0.2);
  }

  @Test
  void rejects_integer_access_to_decimal_parameter() {
    StrategyParameters parameters = StrategyParameters.resolve(DECIMAL_DESCRIPTOR, Map.of());

    assertThatThrownBy(() -> parameters.integer("alpha"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void fills_defaults_when_values_are_missing() {
    StrategyParameters parameters = StrategyParameters.resolve(DESCRIPTOR, Map.of());

    assertThat(parameters.choice("maType")).isEqualTo("SMA");
    assertThat(parameters.integer("shortWindow")).isEqualTo(7);
    assertThat(parameters.integer("longWindow")).isEqualTo(21);
  }

  @Test
  void uses_given_values() {
    StrategyParameters parameters =
        StrategyParameters.resolve(DESCRIPTOR, Map.of("maType", "EMA", "shortWindow", " 10 "));

    assertThat(parameters.choice("maType")).isEqualTo("EMA");
    assertThat(parameters.integer("shortWindow")).isEqualTo(10);
    assertThat(parameters.integer("longWindow")).isEqualTo(21);
  }

  @ParameterizedTest
  @ValueSource(strings = {"7.5", "abc"})
  void rejects_non_integer(String value) {
    assertRejected("shortWindow", value, "Debe ser un número entero");
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "201"})
  void rejects_out_of_range(String value) {
    assertRejected("shortWindow", value, "Debe estar entre 2 y 200");
  }

  @Test
  void rejects_unknown_choice() {
    assertRejected("maType", "WMA", "Valor no permitido. Opciones: SMA, EMA");
  }

  @Test
  void rejects_unknown_parameter() {
    assertRejected("foo", "1", "Parámetro desconocido");
  }

  @ParameterizedTest
  @ValueSource(strings = {"maType", "nope"})
  void rejects_access_to_undeclared_or_mistyped_parameter(String name) {
    StrategyParameters parameters = StrategyParameters.resolve(DESCRIPTOR, Map.of());

    assertThatThrownBy(() -> parameters.integer(name)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_choice_access_to_integer_parameter() {
    StrategyParameters parameters = StrategyParameters.resolve(DESCRIPTOR, Map.of());

    assertThatThrownBy(() -> parameters.choice("shortWindow"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void resolves_decimal_default_and_given_value() {
    assertThat(StrategyParameters.resolve(PERCENT_DESCRIPTOR, Map.of()).decimal("annualDrift"))
        .isEqualTo(0.08);
    assertThat(
            StrategyParameters.resolve(PERCENT_DESCRIPTOR, Map.of("annualDrift", "-0.05"))
                .decimal("annualDrift"))
        .isEqualTo(-0.05);
  }

  @Test
  void rejects_out_of_range_percent_naming_the_parameter() {
    assertThatThrownBy(
            () -> StrategyParameters.resolve(PERCENT_DESCRIPTOR, Map.of("annualDrift", "1.5")))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            exception -> {
              assertThat(exception.parameter()).isEqualTo("annualDrift");
              assertThat(exception).hasMessage("Debe estar entre -100 % y 100 %");
            });
  }

  @ParameterizedTest
  @ValueSource(strings = {"window", "nope"})
  void rejects_decimal_access_to_undeclared_or_mistyped_parameter(String name) {
    StrategyParameters parameters = StrategyParameters.resolve(PERCENT_DESCRIPTOR, Map.of());

    assertThatThrownBy(() -> parameters.decimal(name)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_integer_access_to_percent_parameter() {
    StrategyParameters parameters = StrategyParameters.resolve(PERCENT_DESCRIPTOR, Map.of());

    assertThatThrownBy(() -> parameters.integer("annualDrift"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static void assertRejected(String parameter, String value, String message) {
    assertThatThrownBy(() -> StrategyParameters.resolve(DESCRIPTOR, Map.of(parameter, value)))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            exception -> {
              assertThat(exception.parameter()).isEqualTo(parameter);
              assertThat(exception).hasMessage(message);
            });
  }
}
