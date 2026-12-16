package com.simulator.domain.calibration;

import com.simulator.domain.option.MarketImpliedVolatility;
import com.simulator.domain.option.TimeToExpiry;
import com.simulator.domain.rates.RateCurve;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

public final class ContractScreen {

  private final double maxRelativeSpread;

  public ContractScreen(double maxRelativeSpread) {
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(maxRelativeSpread > 0 && Double.isFinite(maxRelativeSpread))) {
      throw new IllegalArgumentException(
          "maxRelativeSpread must be positive and finite: " + maxRelativeSpread);
    }
    this.maxRelativeSpread = maxRelativeSpread;
  }

  public Optional<ExclusionReason> exclusion(
      MarketOptionQuote contract,
      LocalDate date,
      double spot,
      RateCurve curve,
      double dividendYield) {
    Objects.requireNonNull(contract, "contract");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(curve, "curve");

    // Un contrato que vence hoy tiene T = 0 al cierre: no hay IV que invertir ni cotas abiertas.
    if (!contract.expiry().isAfter(date)) {
      return Optional.of(ExclusionReason.EXPIRED);
    }
    if (contract.bid() == 0 || contract.ask() == 0) {
      return Optional.of(ExclusionReason.ZERO_PRICE);
    }
    if (contract.bid() > contract.ask()) {
      return Optional.of(ExclusionReason.CROSSED);
    }
    // Con bid > 0 y ask >= bid el mid es positivo, así que la división es segura.
    if ((contract.ask() - contract.bid()) / contract.mid() > maxRelativeSpread) {
      return Optional.of(ExclusionReason.WIDE_SPREAD);
    }
    double years = TimeToExpiry.years(date, contract.expiry(), 0);
    boolean withinBounds =
        MarketImpliedVolatility.withinBounds(
            contract.type(),
            contract.mid(),
            spot,
            contract.strike(),
            years,
            curve.rate(years),
            dividendYield);
    return withinBounds ? Optional.empty() : Optional.of(ExclusionReason.ARBITRAGE_BOUNDS);
  }
}
