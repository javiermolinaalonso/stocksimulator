package com.simulator.domain.calibration;

import com.simulator.domain.option.BlackScholes;
import com.simulator.domain.option.MarketImpliedVolatility;
import com.simulator.domain.option.TimeToExpiry;
import com.simulator.domain.rates.RateCurve;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

public final class MarketQuotes {

  private MarketQuotes() {}

  public static PreparedSnapshot prepare(
      MarketSnapshot snapshot,
      RateCurve curve,
      double defaultDividendYield,
      ContractScreen screen) {
    Objects.requireNonNull(snapshot, "snapshot");
    Objects.requireNonNull(curve, "curve");
    Objects.requireNonNull(screen, "screen");

    // El mismo q alimenta el filtro, la inversión y la vega: con q distintos, las cotas y la IV
    // describirían contratos con distinto forward.
    double dividendYield = snapshot.dividendYieldOr(defaultDividendYield);
    Map<ExclusionReason, Integer> exclusions = new EnumMap<>(ExclusionReason.class);
    for (ExclusionReason reason : ExclusionReason.values()) {
      exclusions.put(reason, 0);
    }
    List<PreparedContract> contracts = new ArrayList<>();
    for (MarketOptionQuote quote : snapshot.contracts()) {
      ExclusionReason reason =
          screen
              .exclusion(quote, snapshot.date(), snapshot.spot(), curve, dividendYield)
              .orElse(null);
      if (reason == null) {
        Optional<PreparedContract> contract = contract(snapshot, quote, curve, dividendYield);
        if (contract.isPresent()) {
          contracts.add(contract.get());
          continue;
        }
        reason = ExclusionReason.VOLATILITY_OUT_OF_RANGE;
      }
      exclusions.merge(reason, 1, Integer::sum);
    }
    return new PreparedSnapshot(
        snapshot.symbol(),
        snapshot.date(),
        snapshot.spot(),
        dividendYield,
        snapshot.hasMarketDividend(),
        contracts,
        exclusions);
  }

  private static Optional<PreparedContract> contract(
      MarketSnapshot snapshot, MarketOptionQuote quote, RateCurve curve, double dividendYield) {
    double years = TimeToExpiry.years(snapshot.date(), quote.expiry(), 0);
    double rate = curve.rate(years);
    OptionalDouble volatility =
        MarketImpliedVolatility.solve(
            quote.type(), quote.mid(), snapshot.spot(), quote.strike(), years, rate, dividendYield);
    if (volatility.isEmpty()) {
      return Optional.empty();
    }
    double vega =
        BlackScholes.value(
                quote.type(),
                snapshot.spot(),
                quote.strike(),
                years,
                volatility.getAsDouble(),
                rate,
                dividendYield)
            .vega();
    long days = ChronoUnit.DAYS.between(snapshot.date(), quote.expiry());
    return Optional.of(
        new PreparedContract(
            quote.type(),
            quote.strike(),
            quote.expiry(),
            days,
            years,
            TenorBucket.of(days),
            MoneynessBucket.of(snapshot.spot(), quote.strike()),
            volatility.getAsDouble(),
            vega));
  }
}
