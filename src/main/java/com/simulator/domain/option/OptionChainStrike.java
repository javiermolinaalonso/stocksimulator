package com.simulator.domain.option;

import java.util.Objects;

public record OptionChainStrike(double strike, OptionQuote call, OptionQuote put) {

  public OptionChainStrike {
    Objects.requireNonNull(call, "La cotización de la call");
    Objects.requireNonNull(put, "La cotización de la put");
  }
}
