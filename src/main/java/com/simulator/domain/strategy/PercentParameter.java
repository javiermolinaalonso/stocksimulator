package com.simulator.domain.strategy;

/**
 * Porcentaje guardado y validado como fracción (0.08 = 8 %): el valor llega al motor sin
 * conversiones y el texto de entrada se recupera bit a bit.
 */
public record PercentParameter(
    String name, String label, double defaultValue, double min, double max)
    implements ParameterSpec {

  public PercentParameter {
    DecimalInput.requireRange(defaultValue, min, max);
  }

  @Override
  public Double resolve(String raw) {
    return DecimalInput.resolve(name, raw, defaultValue, min, max, PercentParameter::asPercent);
  }

  // El formato evita el ruido de coma flotante de min * 100 (0.07 * 100 = 7.000000000000001).
  private static String asPercent(double fraction) {
    return DecimalInput.format("0.##", fraction * 100) + " %";
  }
}
