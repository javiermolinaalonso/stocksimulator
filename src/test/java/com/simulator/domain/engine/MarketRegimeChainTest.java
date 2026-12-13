package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.within;

import com.simulator.support.SequenceRandom;
import com.simulator.support.TestMarketRegimes;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MarketRegimeChainTest {

  private static final MarketRegime B = MarketRegime.CALM_BULL;
  private static final MarketRegime S = MarketRegime.SIDEWAYS;
  private static final MarketRegime X = MarketRegime.VOLATILE_BEAR;

  private static final double[] PI = {13608 / 26817.0, 9555 / 26817.0, 3654 / 26817.0};
  // Margen para esquivar el redondeo en los límites de la CDF sin invadir el tramo contiguo.
  private static final double EDGE = 1e-9;

  private final MarketRegimeChain chain = TestMarketRegimes.chain();

  @Test
  void leaves_each_regime_once_per_mean_duration() {
    double[][] expected = {
      {188 / 189.0, 0.7 / 189, 0.3 / 189},
      {0.6 / 105, 104 / 105.0, 0.4 / 105},
      {0.3 / 63, 0.7 / 63, 62 / 63.0}
    };
    MarketRegime[] regimes = MarketRegime.values();

    for (int i = 0; i < 3; i++) {
      double rowSum = 0;
      for (int j = 0; j < 3; j++) {
        double p = chain.transitionProbability(regimes[i], regimes[j]);
        assertThat(p).isCloseTo(expected[i][j], within(1e-15));
        rowSum += p;
      }
      assertThat(rowSum).isCloseTo(1.0, within(1e-15));
    }
  }

  @Test
  void mean_duration_is_the_table_value() {
    assertThat((double) chain.meanDuration(B)).isEqualTo(189.0);
    assertThat((double) chain.meanDuration(S)).isEqualTo(105.0);
    assertThat((double) chain.meanDuration(X)).isEqualTo(63.0);
  }

  @Test
  void a_regime_with_a_one_session_duration_always_leaves() {
    MarketRegimeChain oneSession = TestMarketRegimes.chainWithVolatileBearDuration(1);

    assertThat(oneSession.transitionProbability(X, X)).isCloseTo(0.0, within(1e-15));
    assertThat(oneSession.transitionProbability(X, B)).isCloseTo(0.3, within(1e-15));
    assertThat(oneSession.transitionProbability(X, S)).isCloseTo(0.7, within(1e-15));
  }

  @Test
  void stationary_distribution_weights_the_exit_chain_by_duration() {
    assertThat(chain.stationaryProbability(B)).isCloseTo(PI[0], within(1e-12));
    assertThat(chain.stationaryProbability(S)).isCloseTo(PI[1], within(1e-12));
    assertThat(chain.stationaryProbability(X)).isCloseTo(PI[2], within(1e-12));
    assertThat(PI[0]).isCloseTo(0.5074, within(1e-4));
  }

  @Test
  void stationary_distribution_is_invariant() {
    for (MarketRegime to : MarketRegime.values()) {
      double flow = 0;
      for (MarketRegime from : MarketRegime.values()) {
        flow += chain.stationaryProbability(from) * chain.transitionProbability(from, to);
      }
      assertThat(flow).isCloseTo(chain.stationaryProbability(to), within(1e-14));
    }
  }

  @Test
  void volatility_multipliers_keep_the_average_variance() {
    double variance = 0;
    for (MarketRegime r : MarketRegime.values()) {
      variance += chain.stationaryProbability(r) * Math.pow(chain.volatilityMultiplier(r), 2);
    }

    assertThat(variance).isCloseTo(1.0, within(1e-12));
    assertThat(chain.volatilityMultiplier(X) / chain.volatilityMultiplier(B))
        .isCloseTo(2.25, within(1e-12));
    assertThat(chain.volatilityMultiplier(B)).isCloseTo(0.75507, within(1e-5));
    assertThat(chain.volatilityMultiplier(S)).isCloseTo(0.94384, within(1e-5));
    assertThat(chain.volatilityMultiplier(X)).isCloseTo(1.69892, within(1e-5));
  }

  @Test
  void drift_shifts_average_to_zero() {
    double c = 1058.4 / 26817;
    double average = 0;
    for (MarketRegime r : MarketRegime.values()) {
      average += chain.stationaryProbability(r) * chain.driftShift(r);
    }

    assertThat(average).isCloseTo(0.0, within(1e-15));
    assertThat(chain.driftShift(B)).isCloseTo(0.4 - c, within(1e-12));
    assertThat(chain.driftShift(S)).isCloseTo(-c, within(1e-12));
    assertThat(chain.driftShift(X)).isCloseTo(-1.2 - c, within(1e-12));
  }

  static Stream<Arguments> profiles() {
    return Stream.of(
        Arguments.of(0.08, 0.25),
        Arguments.of(0.10, 0.40),
        Arguments.of(-0.05, 0.60),
        Arguments.of(0.07, 0.0));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void regimes_keep_the_profile_drift_and_variance(double drift, double volatility) {
    double meanDrift = 0;
    double meanVariance = 0;
    for (MarketRegime r : MarketRegime.values()) {
      double pi = chain.stationaryProbability(r);
      meanDrift += pi * chain.regimeDrift(r, drift, volatility);
      meanVariance += pi * Math.pow(chain.regimeVolatility(r, volatility), 2);
    }

    assertThat(meanDrift).isCloseTo(drift, within(1e-12));
    assertThat(meanVariance).isCloseTo(volatility * volatility, within(1e-12));
  }

  @ParameterizedTest
  @MethodSource("profiles")
  void mean_log_return_equals_the_plain_gbm(double drift, double volatility) {
    double meanLogReturn = 0;
    for (MarketRegime r : MarketRegime.values()) {
      double sigma = chain.regimeVolatility(r, volatility);
      meanLogReturn +=
          chain.stationaryProbability(r)
              * (chain.regimeDrift(r, drift, volatility) - sigma * sigma / 2);
    }

    assertThat(meanLogReturn).isCloseTo(drift - volatility * volatility / 2, within(1e-12));
  }

  @Test
  void a_zero_volatility_profile_gives_every_regime_the_profile_drift_and_no_volatility() {
    for (MarketRegime r : MarketRegime.values()) {
      assertThat(chain.regimeDrift(r, 0.07, 0.0)).isCloseTo(0.07, within(1e-15));
      assertThat(chain.regimeVolatility(r, 0.0)).isEqualTo(0.0);
    }
  }

  @Test
  void regime_drift_and_volatility_follow_the_multipliers() {
    assertThat(chain.regimeDrift(X, 0.08, 0.25))
        .isCloseTo(0.08 + 0.25 * chain.driftShift(X), within(1e-15));
    assertThat(chain.regimeVolatility(X, 0.25))
        .isCloseTo(0.25 * chain.volatilityMultiplier(X), within(1e-15));
  }

  static Stream<Arguments> initialDraws() {
    return Stream.of(
        Arguments.of(0.0, B),
        Arguments.of(PI[0] - EDGE, B),
        Arguments.of(PI[0] + EDGE, S),
        Arguments.of(PI[0] + PI[1] - EDGE, S),
        Arguments.of(PI[0] + PI[1] + EDGE, X),
        Arguments.of(Math.nextDown(1.0), X));
  }

  @ParameterizedTest
  @MethodSource("initialDraws")
  void initial_regime_inverts_the_stationary_cdf(double u, MarketRegime expected) {
    assertThat(chain.initial(new SequenceRandom(u))).isEqualTo(expected);
  }

  static Stream<Arguments> nextDraws() {
    return Stream.of(
        Arguments.of(B, 0.5, B),
        Arguments.of(B, 188 / 189.0 + EDGE, S),
        Arguments.of(B, Math.nextDown(1.0), X),
        Arguments.of(S, 0.0, B),
        Arguments.of(S, 0.5, S),
        Arguments.of(S, Math.nextDown(1.0), X),
        Arguments.of(X, 0.0, B),
        Arguments.of(X, 0.01, S),
        Arguments.of(X, 0.5, X));
  }

  @ParameterizedTest
  @MethodSource("nextDraws")
  void next_regime_inverts_the_transition_row(MarketRegime from, double u, MarketRegime expected) {
    assertThat(chain.next(from, new SequenceRandom(u))).isEqualTo(expected);
  }

  @Test
  void never_returns_a_regime_with_zero_probability() {
    MarketRegimeChain oneSession = TestMarketRegimes.chainWithVolatileBearDuration(1);

    assertThat(oneSession.next(X, new SequenceRandom(Math.nextDown(1.0)))).isEqualTo(S);
  }

  @Test
  void initial_regimes_follow_the_stationary_distribution() {
    int seeds = 10_000;
    int[] counts = new int[3];
    for (int seed = 0; seed < seeds; seed++) {
      counts[chain.initial(new SeededRandomProvider(seed)).ordinal()]++;
    }

    for (int i = 0; i < 3; i++) {
      double tolerance = 4 * Math.sqrt(PI[i] * (1 - PI[i]) / seeds);
      assertThat(counts[i] / (double) seeds).isCloseTo(PI[i], within(tolerance));
    }
  }

  private List<MarketRegime> sequence(long seed) {
    RandomProvider random = new SeededRandomProvider(seed);
    List<MarketRegime> regimes = new ArrayList<>();
    MarketRegime current = chain.initial(random);
    regimes.add(current);
    for (int i = 0; i < 2520; i++) {
      current = chain.next(current, random);
      regimes.add(current);
    }
    return regimes;
  }

  @Test
  void same_seed_gives_the_same_regime_sequence() {
    assertThat(sequence(42)).isEqualTo(sequence(42)).isNotEqualTo(sequence(43));
  }

  @Test
  void the_initial_regime_is_the_first_draw_of_the_path() {
    assertThat(sequence(42).get(0)).isEqualTo(chain.initial(new SeededRandomProvider(42)));
  }

  @Test
  void regimes_are_listed_calm_bull_sideways_volatile_bear() {
    assertThat(MarketRegime.values()).containsExactly(B, S, X);
  }

  private static List<Double> row(double a, double b, double c) {
    return List.of(a, b, c);
  }

  static Stream<Arguments> invalidChains() {
    List<RegimeSpec> specs = TestMarketRegimes.specs();
    List<List<Double>> exits = TestMarketRegimes.exitShares();
    RegimeSpec extra = new RegimeSpec(10, 1.0, 0.0);
    List<Double> second = exits.get(1);
    List<Double> third = exits.get(2);
    return Stream.of(
        Arguments.of("two regimes", specs.subList(0, 2), exits),
        Arguments.of(
            "four regimes", List.of(specs.get(0), specs.get(1), specs.get(2), extra), exits),
        Arguments.of("two rows", specs, exits.subList(0, 2)),
        Arguments.of("four rows", specs, List.of(exits.get(0), second, third, row(0, 0.5, 0.5))),
        Arguments.of("two columns", specs, List.of(List.of(0.0, 1.0), second, third)),
        Arguments.of("four columns", specs, List.of(List.of(0.0, 0.7, 0.3, 0.0), second, third)),
        Arguments.of("non zero diagonal", specs, List.of(row(0.1, 0.6, 0.3), second, third)),
        Arguments.of("negative share", specs, List.of(row(0.0, 1.3, -0.3), second, third)),
        Arguments.of("NaN share", specs, List.of(row(0.0, Double.NaN, 0.3), second, third)),
        Arguments.of(
            "infinite share",
            specs,
            List.of(row(0.0, Double.POSITIVE_INFINITY, 0.3), second, third)),
        Arguments.of("row summing below 1", specs, List.of(row(0.0, 0.7, 0.29), second, third)),
        Arguments.of("row summing above 1", specs, List.of(row(0.0, 0.7, 0.31), second, third)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidChains")
  void rejects_an_invalid_chain(String name, List<RegimeSpec> specs, List<List<Double>> exits) {
    assertThatIllegalArgumentException().isThrownBy(() -> new MarketRegimeChain(specs, exits));
  }

  @Test
  void accepts_a_row_sum_within_the_tolerance() {
    List<List<Double>> shares = TestMarketRegimes.exitShares();
    List<List<Double>> exits = List.of(row(0.0, 0.7, 0.3 + 1e-10), shares.get(1), shares.get(2));

    assertThat(new MarketRegimeChain(TestMarketRegimes.specs(), exits)).isNotNull();
  }

  @Test
  void rejects_null_lists() {
    List<RegimeSpec> specs = TestMarketRegimes.specs();
    List<List<Double>> exits = TestMarketRegimes.exitShares();

    assertThatNullPointerException().isThrownBy(() -> new MarketRegimeChain(null, exits));
    assertThatNullPointerException().isThrownBy(() -> new MarketRegimeChain(specs, null));
  }
}
