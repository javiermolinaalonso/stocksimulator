package com.simulator.api.mappers;

import com.simulator.api.response.PriceModelDto;
import com.simulator.domain.strategy.StrategyDescriptor;

public final class PriceModelMapper {

  private PriceModelMapper() {}

  public static PriceModelDto toDto(StrategyDescriptor descriptor) {
    return new PriceModelDto(
        descriptor.id(),
        descriptor.name(),
        descriptor.parameters().stream().map(StrategyMapper::toDto).toList());
  }
}
