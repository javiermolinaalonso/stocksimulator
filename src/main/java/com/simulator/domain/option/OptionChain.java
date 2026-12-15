package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record OptionChain(
    LocalDate session, double spot, double riskFreeRate, List<OptionChainExpiry> expiries) {

  public OptionChain {
    Objects.requireNonNull(session, "La sesión");
    expiries = List.copyOf(Objects.requireNonNull(expiries, "Los vencimientos"));
  }
}
