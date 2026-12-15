package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record OptionChainExpiry(
    LocalDate expiry, ExpiryTenor tenor, double years, List<OptionChainStrike> strikes) {

  public OptionChainExpiry {
    Objects.requireNonNull(expiry, "El vencimiento");
    Objects.requireNonNull(tenor, "El plazo del vencimiento");
    strikes = List.copyOf(Objects.requireNonNull(strikes, "Los strikes"));
  }
}
