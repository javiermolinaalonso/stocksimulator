package com.simulator.api.mappers;

import com.simulator.api.response.StrategyDto;
import com.simulator.api.response.StrategyParameterDto;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.ParameterSpec;
import com.simulator.domain.strategy.StrategyDescriptor;
import java.util.List;

public final class StrategyMapper {

  private StrategyMapper() {}

  public static StrategyDto toDto(StrategyDescriptor descriptor) {
    return new StrategyDto(
        descriptor.id(),
        descriptor.name(),
        descriptor.parameters().stream().map(StrategyMapper::toDto).toList());
  }

  private static StrategyParameterDto toDto(ParameterSpec spec) {
    return switch (spec) {
      case IntegerParameter p ->
          new StrategyParameterDto(
              p.name(),
              p.label(),
              "INTEGER",
              Integer.toString(p.defaultValue()),
              (double) p.min(),
              (double) p.max(),
              List.of());
      case ChoiceParameter p ->
          new StrategyParameterDto(
              p.name(), p.label(), "CHOICE", p.defaultValue(), null, null, p.options());
      // Temporal: mantiene compilable el mapper cuando el dominio añada tipos nuevos; #106 la
      // sustituye por el caso explícito PERCENT.
      default ->
          throw new IllegalArgumentException("Tipo de parámetro no soportado: " + spec.name());
    };
  }
}
