package com.simulator.domain.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class StrategyDescriptorTest {

  private static final IntegerParameter SHORT_WINDOW =
      new IntegerParameter("shortWindow", "Ventana corta", 7, 2, 200);

  static Stream<Arguments> blankIdOrName() {
    return Stream.of(
        Arguments.of("", "Cruce de medias"),
        Arguments.of(" ", "Cruce de medias"),
        Arguments.of("ma-crossover", ""),
        Arguments.of("ma-crossover", " "));
  }

  @ParameterizedTest
  @MethodSource("blankIdOrName")
  void rejects_blank_id_or_name(String id, String name) {
    assertThatThrownBy(() -> new StrategyDescriptor(id, name, List.of(SHORT_WINDOW)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_duplicated_parameter_names() {
    IntegerParameter duplicated = new IntegerParameter("shortWindow", "Otra ventana", 5, 2, 50);

    assertThatThrownBy(() ->
            new StrategyDescriptor(
                "ma-crossover", "Cruce de medias", List.of(SHORT_WINDOW, duplicated)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void copies_parameter_list() {
    List<ParameterSpec> parameters = new ArrayList<>(List.of(SHORT_WINDOW));
    StrategyDescriptor descriptor =
        new StrategyDescriptor("ma-crossover", "Cruce de medias", parameters);

    parameters.add(new IntegerParameter("longWindow", "Ventana larga", 21, 3, 400));

    assertThat(descriptor.parameters()).containsExactly(SHORT_WINDOW);
  }

  @ParameterizedTest
  @CsvSource({"7, 8, 20", "7, 2, 6"})
  void integer_parameter_requires_min_le_default_le_max(int defaultValue, int min, int max) {
    assertThatThrownBy(() -> new IntegerParameter("w", "Ventana", defaultValue, min, max))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void integer_parameter_accepts_default_within_range() {
    assertThatCode(() -> new IntegerParameter("w", "Ventana", 7, 2, 200))
        .doesNotThrowAnyException();
  }

  @ParameterizedTest
  @ValueSource(strings = {"WMA", ""})
  void choice_parameter_requires_default_among_options(String defaultValue) {
    assertThatThrownBy(() ->
            new ChoiceParameter("maType", "Tipo de media", defaultValue, List.of("SMA", "EMA")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void choice_parameter_rejects_empty_options() {
    assertThatThrownBy(() -> new ChoiceParameter("maType", "Tipo de media", "SMA", List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
