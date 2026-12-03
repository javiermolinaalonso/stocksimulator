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
