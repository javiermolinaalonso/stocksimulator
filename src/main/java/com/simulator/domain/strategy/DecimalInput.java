package com.simulator.domain.strategy;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.function.DoubleFunction;

final class DecimalInput {

  private DecimalInput() {}

  static void requireRange(double defaultValue, double min, double max) {
    if (!Double.isFinite(defaultValue) || !Double.isFinite(min) || !Double.isFinite(max)) {
      throw new IllegalArgumentException("defaultValue, min and max must be finite");
    }
    // También rechaza min > max: ningún valor cabe en un rango invertido.
    if (defaultValue < min || defaultValue > max) {
      throw new IllegalArgumentException("defaultValue must be within [min, max]");
    }
  }

  static double resolve(
      String name,
      String raw,
      double defaultValue,
      double min,
      double max,
      DoubleFunction<String> boundText) {
    if (raw == null) {
      return defaultValue;
    }
    double value = parse(name, raw);
    if (value < min || value > max) {
      throw new InvalidStrategyParameterException(
          name, "Debe estar entre " + boundText.apply(min) + " y " + boundText.apply(max));
    }
    return value;
  }

  // Locale.ROOT fija el punto decimal: el texto llega al cliente tal cual.
  static String format(String pattern, double value) {
    return new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
  }

  private static double parse(String name, String raw) {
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
}
