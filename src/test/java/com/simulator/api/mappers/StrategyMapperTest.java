package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.response.StrategyDto;
import com.simulator.api.response.StrategyParameterDto;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.DecimalParameter;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.ParameterSpec;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import java.util.List;
import org.junit.jupiter.api.Test;

// Descriptores inventados a propósito: el mapper no debe conocer estrategias concretas (CA-17).
class StrategyMapperTest {

  private static StrategyDto map(ParameterSpec... parameters) {
    return StrategyMapper.toDto(new StrategyDescriptor("generic", "Genérica", List.of(parameters)));
  }

  @Test
  void maps_strategy_identity() {
    StrategyDto dto =
        StrategyMapper.toDto(new StrategyDescriptor("breakout", "Ruptura", List.of()));

    assertThat(dto.id()).isEqualTo("breakout");
    assertThat(dto.name()).isEqualTo("Ruptura");
    assertThat(dto.parameters()).isEmpty();
  }

  @Test
  void maps_integer_parameter() {
    StrategyDto dto = map(new IntegerParameter("lookback", "Retroceso", 14, 5, 60));

    assertThat(dto.parameters())
        .containsExactly(
            new StrategyParameterDto(
                "lookback", "Retroceso", "INTEGER", "14", 5.0, 60.0, List.of()));
  }

  @Test
  void maps_negative_integer_default_as_text() {
    StrategyDto dto = map(new IntegerParameter("offset", "Desplazamiento", -3, -10, 10));

    StrategyParameterDto parameter = dto.parameters().getFirst();
    assertThat(parameter.defaultValue()).isEqualTo("-3");
    assertThat(parameter.min()).isEqualTo(-10.0);
    assertThat(parameter.max()).isEqualTo(10.0);
  }

  @Test
  void maps_integer_range_as_nullable_decimals() {
    StrategyParameterDto parameter =
        map(new IntegerParameter("offset", "Desplazamiento", -3, -10, 10)).parameters().getFirst();

    Double min = parameter.min();
    Double max = parameter.max();
    assertThat(min).isEqualTo(-10.0);
    assertThat(max).isEqualTo(10.0);
  }

  @Test
  void maps_choice_parameter() {
    StrategyDto dto =
        map(new ChoiceParameter("source", "Precio", "CLOSE", List.of("OPEN", "CLOSE", "HL2")));

    assertThat(dto.parameters())
        .containsExactly(
            new StrategyParameterDto(
                "source",
                "Precio",
                "CHOICE",
                "CLOSE",
                null,
                null,
                List.of("OPEN", "CLOSE", "HL2")));
  }

  @Test
  void maps_percent_parameter_as_fractions() {
    StrategyDto dto = map(new PercentParameter("drift", "Deriva", 0.08, -1.0, 1.0));

    assertThat(dto.parameters())
        .containsExactly(
            new StrategyParameterDto("drift", "Deriva", "PERCENT", "0.08", -1.0, 1.0, List.of()));
  }

  @Test
  void maps_percent_default_with_double_to_string() {
    StrategyParameterDto parameter =
        map(new PercentParameter("vol", "Volatilidad", 0.25, 0.0, 2.0)).parameters().getFirst();

    assertThat(parameter.defaultValue()).isEqualTo(Double.toString(0.25));
    assertThat(parameter.min()).isZero();
    assertThat(parameter.max()).isEqualTo(2.0);
    assertThat(parameter.options()).isEmpty();
  }

  @Test
  void maps_a_decimal_parameter() {
    StrategyDto dto = map(new DecimalParameter("degreesOfFreedom", "ν (colas)", 7.0, 2.0, 100.0));

    assertThat(dto.parameters())
        .containsExactly(
            new StrategyParameterDto(
                "degreesOfFreedom", "ν (colas)", "DECIMAL", "7.0", 2.0, 100.0, List.of()));
  }

  @Test
  void maps_decimal_bounds_and_default_without_scaling() {
    StrategyParameterDto parameter =
        map(new DecimalParameter("alpha", "α (reacción)", 0.05, 0.0, 1.0)).parameters().getFirst();

    assertThat(parameter.defaultValue()).isEqualTo("0.05");
    assertThat(parameter.min()).isZero();
    assertThat(parameter.max()).isEqualTo(1.0);
    assertThat(parameter.options()).isEmpty();
  }

  @Test
  void keeps_parameter_order() {
    StrategyDto dto =
        map(
            new IntegerParameter("zeta", "Zeta", 1, 1, 9),
            new ChoiceParameter("alpha", "Alfa", "B", List.of("A", "B")),
            new IntegerParameter("mu", "Mu", 2, 1, 9));

    assertThat(dto.parameters())
        .extracting(StrategyParameterDto::name)
        .containsExactly("zeta", "alpha", "mu");
  }
}
