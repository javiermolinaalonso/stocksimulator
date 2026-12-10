package com.simulator.domain.strategy;

public sealed interface ParameterSpec
    permits IntegerParameter, ChoiceParameter, PercentParameter, DecimalParameter {

  String name();

  String label();

  /**
   * {@code null} significa parámetro no informado y devuelve el valor por defecto.
   *
   * @throws InvalidStrategyParameterException si la entrada del usuario no es válida
   */
  Object resolve(String raw);
}
