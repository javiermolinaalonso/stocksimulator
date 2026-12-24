package com.simulator.domain.forecast;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.PriceProcess;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.engine.SimulationEngine;
import java.time.LocalDate;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;

public final class ForecastFan {

  private static final double ANNUALIZATION =
      Math.sqrt(GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR);

  private ForecastFan() {}

  public static List<ForecastStep> project(
      double lastClose,
      List<LocalDate> sessions,
      int paths,
      long seed,
      LongFunction<RandomProvider> randomFactory,
      Supplier<PriceProcess> startPath) {
    Scenarios scenarios = simulate(lastClose, sessions, paths, seed, randomFactory, startPath);
    return IntStream.range(0, sessions.size())
        .mapToObj(session ->
            new ForecastStep(
                sessions.get(session),
                PercentileBand.of(scenarios.prices()[session]),
                PercentileBand.of(scenarios.volatilities()[session])))
        .toList();
  }

  /** Precio de cada camino en la última sesión, en orden de camino. */
  public static double[] finalPrices(
      double lastClose,
      List<LocalDate> sessions,
      int paths,
      long seed,
      LongFunction<RandomProvider> randomFactory,
      Supplier<PriceProcess> startPath) {
    Scenarios scenarios = simulate(lastClose, sessions, paths, seed, randomFactory, startPath);
    return scenarios.prices()[sessions.size() - 1];
  }

  // Matrices indexadas por [sesión][camino].
  private record Scenarios(double[][] prices, double[][] volatilities) {}

  private static Scenarios simulate(
      double lastClose,
      List<LocalDate> sessions,
      int paths,
      long seed,
      LongFunction<RandomProvider> randomFactory,
      Supplier<PriceProcess> startPath) {
    if (!(lastClose > 0) || !Double.isFinite(lastClose)) {
      throw new IllegalArgumentException("lastClose must be finite and positive");
    }
    if (sessions.isEmpty()) {
      throw new IllegalArgumentException("sessions must not be empty");
    }
    if (paths < 1) {
      throw new IllegalArgumentException("paths must be >= 1");
    }

    double[][] prices = new double[sessions.size()][paths];
    double[][] volatilities = new double[sessions.size()][paths];
    for (int path = 0; path < paths; path++) {
      RandomProvider random = randomFactory.apply(SimulationEngine.scenarioSeed(seed, path));
      PriceProcess process = startPath.get();
      double price = lastClose;
      for (int session = 0; session < sessions.size(); session++) {
        // Antes del rendimiento: es la volatilidad que el modelo aplica a esa sesión, no la
        // siguiente.
        volatilities[session][path] = process.dailyLogVolatility() * ANNUALIZATION;
        // Un solo sorteo por sesión, sin separar gap e intradía como el motor: el modelo estimado
        // describe el rendimiento diario entero y dos choques t sumados adelgazarían las colas.
        price *= Math.exp(process.logReturn(1.0, random));
        process.endSession();
        prices[session][path] = price;
      }
    }
    return new Scenarios(prices, volatilities);
  }
}
