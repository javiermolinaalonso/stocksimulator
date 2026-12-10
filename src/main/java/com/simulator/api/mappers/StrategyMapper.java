package com.simulator.api.mappers;

import com.simulator.api.response.StrategyDto;
import com.simulator.api.response.StrategyParameterDto;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.IntegerParameter;
import com.simulator.domain.strategy.ParameterSpec;
import com.simulator.domain.strategy.PercentParameter;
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

  static StrategyParameterDto toDto(ParameterSpec spec) {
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
      case PercentParameter p ->
          new StrategyParameterDto(
              p.name(),
              p.label(),
              "PERCENT",
              Double.toString(p.defaultValue()),
              p.min(),
              p.max(),
              List.of());
      // Transitorio (#57): deja que el dominio añada un tipo a ParameterSpec; la tarea de api de
      // DECIMAL lo sustituye.
      default ->
          throw new IllegalArgumentException("Tipo de parámetro no soportado: " + spec.name());
    };
  }
}
