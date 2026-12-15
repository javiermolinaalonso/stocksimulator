package com.simulator.domain.option;

import java.util.Objects;

public record OptionQuote(
    double bid,
    double mid,
    double ask,
    double impliedVolatility,
    OptionValuation valuation,
    long volume,
    long openInterest) {

  public OptionQuote {
    // Con 0 <= bid <= mid <= ask basta que ask sea finito para que lo sean los tres; la negación
    // rechaza también NaN.
    if (!(bid >= 0 && bid <= mid && mid <= ask && Double.isFinite(ask))) {
      throw new IllegalArgumentException(
          "Los precios deben cumplir 0 <= bid <= mid <= ask y ser finitos: "
              + bid
              + " / "
              + mid
              + " / "
              + ask);
    }
    if (!(Double.isFinite(impliedVolatility) && impliedVolatility > 0)) {
      throw new IllegalArgumentException(
          "La volatilidad implícita debe ser finita y positiva: " + impliedVolatility);
    }
    Objects.requireNonNull(valuation, "La valoración");
    if (volume < 0 || openInterest < 0) {
      throw new IllegalArgumentException(
          "El volumen y el open interest no pueden ser negativos: "
              + volume
              + " / "
              + openInterest);
    }
  }
}
