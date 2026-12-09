package com.simulator.domain.market;

import java.util.List;
import java.util.Objects;

// currency admite null: la fuente de mercado no siempre la informa.
public record MarketHistory(
    String symbol, String name, String currency, List<MarketSession> sessions) {

  public MarketHistory {
    if (symbol == null || symbol.isBlank()) {
      throw new IllegalArgumentException("symbol must not be blank");
    }
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
    Objects.requireNonNull(sessions, "sessions");
    sessions = List.copyOf(sessions);
  }
}
