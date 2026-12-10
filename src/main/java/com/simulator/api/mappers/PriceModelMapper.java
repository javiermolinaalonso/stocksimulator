package com.simulator.api.mappers;

import com.simulator.api.response.GenerationModelDto;
import com.simulator.api.response.ModelParameterValueDto;
import com.simulator.api.response.PriceModelDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.ParameterSpec;
import com.simulator.domain.strategy.StrategyDescriptor;

public final class PriceModelMapper {

  private PriceModelMapper() {}

  public static PriceModelDto toDto(StrategyDescriptor descriptor) {
    return new PriceModelDto(
        descriptor.id(),
        descriptor.name(),
        descriptor.parameters().stream().map(StrategyMapper::toDto).toList());
  }

  public static GenerationModelDto toGenerationModel(
      PriceModelSettings settings, PriceModels models) {
    StrategyDescriptor descriptor = models.find(settings.modelId()).descriptor();
    return new GenerationModelDto(
        descriptor.id(),
        descriptor.name(),
        models.referenceAnnualVolatility(settings),
        descriptor.parameters().stream().map(spec -> toValue(spec, settings)).toList());
  }

  private static ModelParameterValueDto toValue(ParameterSpec spec, PriceModelSettings settings) {
    return new ModelParameterValueDto(
        spec.name(),
        spec.label(),
        StrategyMapper.toDto(spec).type(),
        settings.parameters().get(spec.name()));
  }
}
