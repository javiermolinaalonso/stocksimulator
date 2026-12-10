package com.simulator.domain.strategy;

/**
 * Decimal con rango cerrado [min, max] que se guarda y se valida tal cual, sin escalar: el texto de
 * entrada se recupera bit a bit.
 */
public record DecimalParameter(
    String name, String label, double defaultValue, double min, double max)
    implements ParameterSpec {

  public DecimalParameter {
    DecimalInput.requireRange(defaultValue, min, max);
  }

  @Override
  public Double resolve(String raw) {
    return DecimalInput.resolve(name, raw, defaultValue, min, max, DecimalParameter::asText);
  }

  // El patrón evita el ruido de coma flotante y el «.0» sobrante en el mensaje.
  private static String asText(double bound) {
    return DecimalInput.format("0.######", bound);
  }
}
