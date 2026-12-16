package com.simulator.support;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.Candle;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChainExpiry;
import com.simulator.domain.option.OptionChainStrike;
import com.simulator.domain.option.OptionQuote;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class TestOptionSeries {

  private static final double TRADING_DAYS = 252.0;
  private static final double INITIAL_CLOSE = 100.0;
  private static final long VOLUME = 1_000_000L;

  private TestOptionSeries() {}

  public static List<Candle> fromLogReturns(double... returns) {
    TradingCalendar calendar = TradingCalendar.weekdays();
    List<Candle> candles = new ArrayList<>(returns.length + 1);
    LocalDate date = TestSimulations.START;
    double previousClose = INITIAL_CLOSE;
    candles.add(candle(date, previousClose, previousClose));
    for (double logReturn : returns) {
      date = calendar.nextTradingDay(date);
      double close = previousClose * Math.exp(logReturn);
      candles.add(candle(date, previousClose, close));
      previousClose = close;
    }
    return List.copyOf(candles);
  }

  public static List<Candle> constantMagnitude(double annualVolatility, int returns, long seed) {
    SeededRandomProvider random = new SeededRandomProvider(seed);
    double magnitude = annualVolatility / Math.sqrt(TRADING_DAYS);
    double[] values = new double[returns];
    for (int i = 0; i < returns; i++) {
      values[i] = random.nextDouble() < 0.5 ? magnitude : -magnitude;
    }
    return fromLogReturns(values);
  }

  public static List<Candle> regimeShift(
      double firstVolatility, int firstReturns, double secondVolatility, int secondReturns) {
    double[] values = new double[firstReturns + secondReturns];
    for (int i = 0; i < values.length; i++) {
      double volatility = i < firstReturns ? firstVolatility : secondVolatility;
      double magnitude = volatility / Math.sqrt(TRADING_DAYS);
      values[i] = i % 2 == 0 ? magnitude : -magnitude;
    }
    return fromLogReturns(values);
  }

  public static List<Candle> asymmetric(double rise, double fall, int returns) {
    double[] values = new double[returns];
    for (int i = 0; i < returns; i++) {
      values[i] = i % 2 == 0 ? rise : -fall;
    }
    return fromLogReturns(values);
  }

  // Conserva las fechas y las velas hasta la sesión y sustituye las posteriores por otras muy
  // distintas; con truncate las descarta.
  public static List<Candle> withDifferentFuture(
      List<Candle> candles, int sessionIndex, boolean truncate) {
    List<Candle> result = new ArrayList<>(candles.subList(0, sessionIndex + 1));
    if (truncate) {
      return List.copyOf(result);
    }
    double previousClose = candles.get(sessionIndex).close();
    for (int i = sessionIndex + 1; i < candles.size(); i++) {
      double close = previousClose * (i % 2 == 0 ? 1.07 : 0.93);
      result.add(candle(candles.get(i).date(), previousClose, close));
      previousClose = close;
    }
    return List.copyOf(result);
  }

  public static OptionChain valuationOnly(OptionChain chain) {
    List<OptionChainExpiry> expiries =
        chain.expiries().stream()
            .map(expiry ->
                new OptionChainExpiry(
                    expiry.expiry(),
                    expiry.tenor(),
                    expiry.years(),
                    expiry.strikes().stream()
                        .map(strike ->
                            new OptionChainStrike(
                                strike.strike(),
                                withoutActivity(strike.call()),
                                withoutActivity(strike.put())))
                        .toList()))
            .toList();
    return new OptionChain(chain.session(), chain.spot(), chain.riskFreeRate(), expiries);
  }

  private static OptionQuote withoutActivity(OptionQuote quote) {
    return new OptionQuote(
        quote.bid(), quote.mid(), quote.ask(), quote.impliedVolatility(), quote.valuation(), 0, 0);
  }

  private static Candle candle(LocalDate date, double open, double close) {
    return new Candle(date, open, Math.max(open, close), Math.min(open, close), close, VOLUME);
  }
}
