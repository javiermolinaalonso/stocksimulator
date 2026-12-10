package com.simulator.domain.strategy;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Porcentaje guardado y validado como fracción (0.08 = 8 %): el valor llega al motor sin
 * conversiones y el texto de entrada se recupera bit a bit.
 */
public record PercentParameter(
    String name, String label, double defaultValue, double min, double max)
    implements ParameterSpec {

  public PercentParameter {
    if (!Double.isFinite(defaultValue) || !Double.isFinite(min) || !Double.isFinite(max)) {
      throw new IllegalArgumentException("defaultValue, min and max must be finite");
    }
    // También rechaza min > max: ningún valor cabe en un rango invertido.
    if (defaultValue < min || defaultValue > max) {
      throw new IllegalArgumentException("defaultValue must be within [min, max]");
    }
  }

  @Override
  public Double resolve(String raw) {
    if (raw == null) {
      return defaultValue;
    }
    double value = parse(raw);
    if (value < min || value > max) {
      throw new InvalidStrategyParameterException(
          name, "Debe estar entre " + asPercent(min) + " y " + asPercent(max));
    }
    return value;
  }

  private double parse(String raw) {
    double value;
    try {
      value = Double.parseDouble(raw.strip());
    } catch (NumberFormatException e) {
      value = Double.NaN;
    }
    if (!Double.isFinite(value)) {
      throw new InvalidStrategyParameterException(name, "Debe ser un número");
    }
    return value;
  }

  // El formato evita el ruido de coma flotante de min * 100 (0.07 * 100 = 7.000000000000001).
  private static String asPercent(double fraction) {
    DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
    return format.format(fraction * 100) + " %";
  }
}
