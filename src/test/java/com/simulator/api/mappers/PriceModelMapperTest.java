package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.simulator.api.response.GenerationModelDto;
import com.simulator.api.response.ModelParameterValueDto;
import com.simulator.api.response.PriceModelDto;
import com.simulator.api.response.StrategyParameterDto;
import com.simulator.domain.engine.PriceModel;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.PriceProcess;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.DecimalParameter;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.List;
import java.util.Map;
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
  void maps_the_settings_to_a_generation_model() {
    PriceModels models = PriceModels.standard();
    PriceModelSettings settings =
        models.settings("gbm", Map.of("annualDrift", "0.08", "annualVolatility", "0.3"));

    GenerationModelDto dto = PriceModelMapper.toGenerationModel(settings, models);

    assertThat(dto.id()).isEqualTo("gbm");
    assertThat(dto.name()).isEqualTo("Browniano geométrico");
    assertThat(dto.referenceVolatility()).isEqualTo(0.3);
    assertThat(dto.parameters())
        .containsExactly(
            new ModelParameterValueDto("annualDrift", "Deriva anual", "PERCENT", "0.08"),
            new ModelParameterValueDto("annualVolatility", "Volatilidad anual", "PERCENT", "0.3"));
  }

  private record DecimalModel() implements PriceModel {

    @Override
    public StrategyDescriptor descriptor() {
      return new StrategyDescriptor(
          "decimal",
          "Decimal",
          List.of(new DecimalParameter("degreesOfFreedom", "ν (colas)", 7.0, 2.0, 100.0)));
    }

    @Override
    public PriceProcess startPath(StrategyParameters parameters) {
      throw new UnsupportedOperationException();
    }

    @Override
    public double referenceAnnualVolatility(StrategyParameters parameters) {
      return 0.2;
    }
  }

  @Test
  void maps_a_decimal_parameter_value_with_its_canonical_text() {
    PriceModels models = new PriceModels(List.of(new DecimalModel()));

    GenerationModelDto dto =
        PriceModelMapper.toGenerationModel(models.settings("decimal", Map.of()), models);

    assertThat(dto.parameters())
        .containsExactly(
            new ModelParameterValueDto("degreesOfFreedom", "ν (colas)", "DECIMAL", "7.0"));
  }

  @Test
  void generation_model_parameters_follow_the_descriptor_order_with_defaults_filled_in() {
    PriceModels models = PriceModels.standard();

    GenerationModelDto dto =
        PriceModelMapper.toGenerationModel(
            models.settings("gbm", Map.of("annualVolatility", "0.4")), models);

    assertThat(dto.parameters())
        .extracting(ModelParameterValueDto::name, ModelParameterValueDto::value)
        .containsExactly(tuple("annualDrift", "0.08"), tuple("annualVolatility", "0.4"));
    assertThat(dto.referenceVolatility()).isEqualTo(0.4);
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
