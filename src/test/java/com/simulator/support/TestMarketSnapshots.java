package com.simulator.support;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.model.Candle;
import com.simulator.domain.option.BlackScholes;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.ImpliedVolatilitySurface;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.option.OptionType;
import com.simulator.domain.option.TimeToExpiry;
import com.simulator.domain.rates.RateCurve;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class TestMarketSnapshots {

  public static final double[] STRIKE_FACTORS = {0.85, 0.95, 1.0, 1.05, 1.15};
  public static final int[] EXPIRY_DAYS = {30, 90, 200, 400};

  private static final double BID_FACTOR = 0.995;
  private static final double ASK_FACTOR = 1.005;

  private TestMarketSnapshots() {}

  @FunctionalInterface
  public interface VolatilityAt {
    double at(double strike, LocalDate expiry);
  }

  public static MarketSnapshot priced(
      String symbol,
      double spot,
      LocalDate date,
      VolatilityAt volatility,
      RateCurve curve,
      double pricingDividend,
      Double snapshotDividend) {
    List<MarketOptionQuote> contracts = new ArrayList<>();
    for (int days : EXPIRY_DAYS) {
      LocalDate expiry = date.plusDays(days);
      for (double factor : STRIKE_FACTORS) {
        double strike = spot * factor;
        for (OptionType type : OptionType.values()) {
          double price =
              price(
                  type,
                  spot,
                  strike,
                  date,
                  expiry,
                  volatility.at(strike, expiry),
                  curve,
                  pricingDividend);
          contracts.add(quoteAround(type, strike, expiry, price));
        }
      }
    }
    return new MarketSnapshot(symbol, date, spot, snapshotDividend, contracts);
  }

  public static MarketSnapshot fromProfile(
      String symbol,
      List<Candle> candles,
      int session,
      EquitySurfaceProfile trueProfile,
      RateCurve curve,
      double pricingDividend,
      Double snapshotDividend) {
    ImpliedVolatilitySurface surface =
        new ImpliedVolatilitySurfaces(trueProfile).at(candles, session, List.of());
    double spot = candles.get(session).close();
    return priced(
        symbol,
        spot,
        candles.get(session).date(),
        (strike, expiry) -> surface.volatility(spot, strike, expiry, 0),
        curve,
        pricingDividend,
        snapshotDividend);
  }

  public static MarketSnapshot flatVolatility(
      double volatility, RateCurve curve, double pricingDividend, Double snapshotDividend) {
    return priced(
        "TEST",
        100,
        LocalDate.of(2026, 1, 5),
        (strike, expiry) -> volatility,
        curve,
        pricingDividend,
        snapshotDividend);
  }

  public static double price(
      OptionType type,
      double spot,
      double strike,
      LocalDate date,
      LocalDate expiry,
      double volatility,
      RateCurve curve,
      double dividend) {
    double years = TimeToExpiry.years(date, expiry, 0);
    return BlackScholes.value(type, spot, strike, years, volatility, curve.rate(years), dividend)
        .price();
  }

  public static MarketOptionQuote quoteAround(
      OptionType type, double strike, LocalDate expiry, double price) {
    return new MarketOptionQuote(type, strike, expiry, BID_FACTOR * price, ASK_FACTOR * price);
  }

  public static MarketSnapshot withContracts(MarketSnapshot snapshot, MarketOptionQuote... extra) {
    List<MarketOptionQuote> contracts = new ArrayList<>(snapshot.contracts());
    contracts.addAll(List.of(extra));
    return new MarketSnapshot(
        snapshot.symbol(), snapshot.date(), snapshot.spot(), snapshot.dividendYield(), contracts);
  }
}
