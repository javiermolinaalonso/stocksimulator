package com.simulator.domain.forecast;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.engine.SeedMixer;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.LogReturns;
import com.simulator.domain.statistics.Moments;
import com.simulator.domain.statistics.RealizedStatistics;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongFunction;
import java.util.stream.Stream;

public final class Forecaster {

  public static final int PATHS = 1_000;
  public static final int MAX_HORIZON = 60;
  public static final int DEFAULT_HORIZON = 20;

  private final TradingCalendar calendar;
  private final LongFunction<RandomProvider> randomFactory;
  private final GjrGarchEstimator estimator;

  public Forecaster(
      TradingCalendar calendar,
      LongFunction<RandomProvider> randomFactory,
      GjrGarchEstimator estimator) {
    this.calendar = Objects.requireNonNull(calendar, "calendar");
    this.randomFactory = Objects.requireNonNull(randomFactory, "randomFactory");
    this.estimator = Objects.requireNonNull(estimator, "estimator");
  }

  /** La historia termina en el corte: su última vela es el último dato que se conoce. */
  public Forecast forecast(UUID assetId, List<Candle> history, ForecastMethod method, int horizon) {
    Projection projection = prepare(assetId, history, method, horizon);
    Candle cut = projection.cut();
    List<ForecastStep> steps =
        ForecastFan.project(
            cut.close(),
            projection.sessions(),
            PATHS,
            projection.seed(),
            randomFactory,
            projection.fit()::startPath);
    return new Forecast(method, cut.date(), cut.close(), projection.fit(), steps);
  }

  /** Los precios al vencimiento de los mismos caminos que resume {@link #forecast}. */
  public PriceDistribution distributionAt(
      UUID assetId, List<Candle> history, ForecastMethod method, int horizon) {
    Projection projection = prepare(assetId, history, method, horizon);
    return PriceDistribution.of(
        ForecastFan.finalPrices(
            projection.cut().close(),
            projection.sessions(),
            PATHS,
            projection.seed(),
            randomFactory,
            projection.fit()::startPath));
  }

  private record Projection(Candle cut, ForecastFit fit, long seed, List<LocalDate> sessions) {}

  private Projection prepare(
      UUID assetId, List<Candle> history, ForecastMethod method, int horizon) {
    Objects.requireNonNull(assetId, "assetId");
    Objects.requireNonNull(history, "history");
    Objects.requireNonNull(method, "method");
    if (horizon < 1 || horizon > MAX_HORIZON) {
      throw new IllegalArgumentException("horizon must be in [1, " + MAX_HORIZON + "]: " + horizon);
    }
    if (history.size() < method.minimumSessions()) {
      throw new IllegalArgumentException(
          "at least " + method.minimumSessions() + " sessions are required: " + history.size());
    }
    Candle cut = history.getLast();
    ForecastFit fit = fit(method, history);
    // Ni la trayectoria ni el horizonte entran: un horizonte corto es el principio de uno largo.
    long seed =
        SeedMixer.combine(
            assetId.getMostSignificantBits(),
            assetId.getLeastSignificantBits(),
            cut.date().toEpochDay(),
            method.ordinal());
    List<LocalDate> sessions =
        Stream.iterate(calendar.nextTradingDay(cut.date()), calendar::nextTradingDay)
            .limit(horizon)
            .toList();
    return new Projection(cut, fit, seed, sessions);
  }

  private ForecastFit fit(ForecastMethod method, List<Candle> history) {
    return switch (method) {
      case GBM -> new ForecastFit.Brownian(brownian(history));
      case GJR_GARCH_T -> new ForecastFit.GjrGarch(estimator.estimate(LogReturns.of(history)));
    };
  }

  private static GeometricBrownianMotion brownian(List<Candle> history) {
    double volatility = RealizedStatistics.annualizedVolatility(history).orElseThrow();
    double meanLogReturn = Moments.of(LogReturns.of(history)).mean();
    double drift = GeometricBrownianMotion.annualDrift(meanLogReturn, volatility);
    return new GeometricBrownianMotion(drift, volatility);
  }
}
