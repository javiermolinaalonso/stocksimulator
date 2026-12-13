package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class MarketRegimeStatisticsTest {

  private static final int PATHS = 100;
  private static final int SESSIONS = 2520;
  private static final double TOTAL_SESSIONS = (double) PATHS * SESSIONS;
  private static final long BASE_SEED = 42;
  private static final int INITIAL_SAMPLES = 10_000;
  private static final double Z = 4.0;
  private static final MarketRegime[] REGIMES = MarketRegime.values();

  private static final class Trivial implements PriceProcess {
    @Override
    public double logReturn(double dayFraction, RandomProvider random) {
      return 0;
    }

    @Override
    public double dailyLogVolatility() {
      return 0;
    }
  }

  private record Walk(
      long[] sessionsIn,
      long[] completedSessionsIn,
      long[] exits,
      int pathsVisitingAll,
      int pathsCrossing) {}

  private static final Map<String, Walk> WALKS = new HashMap<>();

  static {
    for (AssetProfile profile : AssetProfiles.standard().all()) {
      WALKS.put(profile.id(), walk(profile.regimes()));
    }
  }

  private static RegimeSwitchingProcess process(MarketRegimeChain chain, long seed) {
    Map<MarketRegime, PriceProcess> processes = new EnumMap<>(MarketRegime.class);
    for (MarketRegime regime : REGIMES) {
      processes.put(regime, new Trivial());
    }
    return new RegimeSwitchingProcess(chain, processes, new SeededRandomProvider(seed));
  }

  // La última racha de cada camino queda cortada por el final del camino: sin salida observada,
  // sumar sus sesiones sesgaría la duración media al alza (hasta ~10 % en el régimen más largo).
  private static Walk walk(MarketRegimeChain chain) {
    long[] sessionsIn = new long[REGIMES.length];
    long[] completedSessionsIn = new long[REGIMES.length];
    long[] exits = new long[REGIMES.length];
    int visitingAll = 0;
    int crossing = 0;
    for (int path = 0; path < PATHS; path++) {
      RegimeSwitchingProcess process = process(chain, BASE_SEED + path);
      boolean[] visited = new boolean[REGIMES.length];
      MarketRegime runRegime = process.regime();
      int runLength = 0;
      for (int session = 0; session < SESSIONS; session++) {
        MarketRegime current = process.regime();
        if (current != runRegime) {
          completedSessionsIn[runRegime.ordinal()] += runLength;
          exits[runRegime.ordinal()]++;
          runRegime = current;
          runLength = 0;
        }
        runLength++;
        sessionsIn[current.ordinal()]++;
        visited[current.ordinal()] = true;
        process.endSession();
      }
      int count = 0;
      for (boolean seen : visited) {
        count += seen ? 1 : 0;
      }
      visitingAll += count == REGIMES.length ? 1 : 0;
      crossing += count >= 2 ? 1 : 0;
    }
    return new Walk(sessionsIn, completedSessionsIn, exits, visitingAll, crossing);
  }

  static Stream<AssetProfile> profiles() {
    return AssetProfiles.standard().all().stream();
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void mean_duration_of_each_regime_matches_its_table_value(AssetProfile profile) {
    Walk walk = WALKS.get(profile.id());
    MarketRegimeChain chain = profile.regimes();

    for (MarketRegime regime : REGIMES) {
      int i = regime.ordinal();
      double configured = chain.meanDuration(regime);
      double expectedExits = TOTAL_SESSIONS * chain.stationaryProbability(regime) / configured;
      double tolerance = Z / Math.sqrt(expectedExits);
      double measured = (double) walk.completedSessionsIn()[i] / walk.exits()[i];

      assertThat(measured / configured - 1)
          .as("relative error of the mean duration of %s in %s", regime, profile.id())
          .isBetween(-tolerance, tolerance);
    }
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void time_share_of_each_regime_matches_the_stationary_distribution(AssetProfile profile) {
    Walk walk = WALKS.get(profile.id());
    MarketRegimeChain chain = profile.regimes();

    for (MarketRegime regime : REGIMES) {
      double pi = chain.stationaryProbability(regime);
      double a = 1.0 / chain.meanDuration(regime);
      double b = a * pi / (1 - pi);
      double standardError = Math.sqrt(pi * (1 - pi) * (2 / (a + b) - 1) / TOTAL_SESSIONS);
      double share = walk.sessionsIn()[regime.ordinal()] / TOTAL_SESSIONS;

      assertThat(share)
          .as("time share of %s in %s", regime, profile.id())
          .isBetween(pi - Z * standardError, pi + Z * standardError);
    }
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void initial_regimes_follow_the_stationary_distribution(AssetProfile profile) {
    long[] starts = new long[REGIMES.length];
    for (int seed = 0; seed < INITIAL_SAMPLES; seed++) {
      starts[process(profile.regimes(), seed).regime().ordinal()]++;
    }

    for (MarketRegime regime : REGIMES) {
      double pi = profile.regimes().stationaryProbability(regime);
      double tolerance = Z * Math.sqrt(pi * (1 - pi) / INITIAL_SAMPLES);

      assertThat((double) starts[regime.ordinal()] / INITIAL_SAMPLES)
          .as("initial share of %s in %s", regime, profile.id())
          .isBetween(pi - tolerance, pi + tolerance);
    }
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void every_path_crosses_regimes(AssetProfile profile) {
    Walk walk = WALKS.get(profile.id());

    assertThat(walk.pathsCrossing()).isEqualTo(PATHS);
    assertThat(walk.pathsVisitingAll()).isGreaterThanOrEqualTo(90);
  }
}
