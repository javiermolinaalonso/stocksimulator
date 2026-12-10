package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.response.PriceModelDto;
import com.simulator.api.response.StrategyParameterDto;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import java.util.List;
import org.junit.jupiter.api.Test;

// Descriptor inventado: el mapper no debe conocer modelos concretos.
class PriceModelMapperTest {

  private static final StrategyDescriptor DESCRIPTOR =
      new StrategyDescriptor(
          "custom",
          "Modelo a medida",
          List.of(
              new PercentParameter("rate", "Tasa", 0.05, -0.5, 0.5),
              new IntegerParameter("span", "Tramo", 10, 1, 30)));

  @Test
  void maps_model_identity() {
    PriceModelDto dto = PriceModelMapper.toDto(DESCRIPTOR);

    assertThat(dto.id()).isEqualTo("custom");
    assertThat(dto.name()).isEqualTo("Modelo a medida");
  }

  @Test
  void maps_parameters_in_order_like_the_strategy_mapper() {
    PriceModelDto dto = PriceModelMapper.toDto(DESCRIPTOR);

    assertThat(dto.parameters())
        .containsExactly(
            new StrategyParameterDto("rate", "Tasa", "PERCENT", "0.05", -0.5, 0.5, List.of()),
            new StrategyParameterDto("span", "Tramo", "INTEGER", "10", 1.0, 30.0, List.of()));
    assertThat(dto.parameters()).isEqualTo(StrategyMapper.toDto(DESCRIPTOR).parameters());
  }
}
