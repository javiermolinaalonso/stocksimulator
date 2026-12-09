package com.simulator.domain.model;

public sealed interface AssetOrigin {

  AssetOrigin SIMULATED = new Simulated();

  record Simulated() implements AssetOrigin {}

  // currency admite null: la fuente de mercado no siempre la informa.
  record Imported(String symbol, String name, String currency) implements AssetOrigin {

    public Imported {
      if (symbol == null || symbol.isBlank()) {
        throw new IllegalArgumentException("symbol must not be blank");
      }
      if (name == null || name.isBlank()) {
        throw new IllegalArgumentException("name must not be blank");
      }
    }
  }
}
