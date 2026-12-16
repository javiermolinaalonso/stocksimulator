package com.simulator.domain.calibration;

import com.simulator.domain.option.OptionType;
import java.time.LocalDate;
import java.util.Objects;

// bid y ask se aceptan a cero o cruzados: es el filtro de contratos quien los excluye y los
// cuenta, no el constructor.
public record MarketOptionQuote(
    OptionType type, double strike, LocalDate expiry, double bid, double ask) {

  public MarketOptionQuote {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(expiry, "expiry");
    if (!(strike > 0 && Double.isFinite(strike))) {
      throw new IllegalArgumentException("strike must be positive and finite: " + strike);
    }
    if (!(bid >= 0 && Double.isFinite(bid))) {
      throw new IllegalArgumentException("bid must be non-negative and finite: " + bid);
    }
    if (!(ask >= 0 && Double.isFinite(ask))) {
      throw new IllegalArgumentException("ask must be non-negative and finite: " + ask);
    }
  }

  public double mid() {
    return (bid + ask) / 2;
  }
}
