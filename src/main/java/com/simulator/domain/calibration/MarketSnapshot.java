package com.simulator.domain.calibration;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

// dividendYield envuelto a propósito: null significa que IBKR no lo dio, y es distinto de un
// 0.0 de mercado (activo que no paga dividendo).
public record MarketSnapshot(
    String symbol,
    LocalDate date,
    double spot,
    Double dividendYield,
    List<MarketOptionQuote> contracts) {

  // El orden canónico hace que el informe no dependa del orden en que se cargaron los contratos.
  private static final Comparator<MarketOptionQuote> CANONICAL_ORDER =
      Comparator.comparing(MarketOptionQuote::expiry)
          .thenComparing(MarketOptionQuote::type)
          .thenComparingDouble(MarketOptionQuote::strike);

  public MarketSnapshot {
    Objects.requireNonNull(symbol, "symbol");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(contracts, "contracts");
    if (symbol.isBlank()) {
      throw new IllegalArgumentException("symbol must not be blank");
    }
    if (!(spot > 0 && Double.isFinite(spot))) {
      throw new IllegalArgumentException("spot must be positive and finite: " + spot);
    }
    if (dividendYield != null && !(dividendYield >= 0 && Double.isFinite(dividendYield))) {
      throw new IllegalArgumentException(
          "dividendYield must be non-negative and finite: " + dividendYield);
    }
    contracts = contracts.stream().sorted(CANONICAL_ORDER).toList();
    for (int i = 1; i < contracts.size(); i++) {
      if (CANONICAL_ORDER.compare(contracts.get(i - 1), contracts.get(i)) == 0) {
        throw new IllegalArgumentException("duplicated contract: " + contracts.get(i));
      }
    }
  }

  public boolean hasMarketDividend() {
    return dividendYield != null;
  }

  public double dividendYieldOr(double fallback) {
    return hasMarketDividend() ? dividendYield : fallback;
  }
}
