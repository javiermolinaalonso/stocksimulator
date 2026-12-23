package com.simulator.domain.estimation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.engine.GjrGarchProcess;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.engine.SeededRandomProvider;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GjrGarchRecoveryTest {

  static final GjrGarchParameters TRUTH = new GjrGarchParameters(0.08, 0.25, 0.05, 0.85, 0.10, 6);
  private static final int SESSIONS = 20_000;

  // La estimación es determinista y cara: los dos casos comparten la de cada semilla.
  private static final Map<Long, GjrGarchEstimate> ESTIMATES = new ConcurrentHashMap<>();

  static double[] simulatedReturns(long seed, int sessions) {
    return simulatedReturns(TRUTH, seed, sessions);
  }

  static double[] simulatedReturns(GjrGarchParameters parameters, long seed, int sessions) {
    GjrGarchProcess process = new GjrGarchProcess(parameters);
    RandomProvider random = new SeededRandomProvider(seed);
    double[] returns = new double[sessions];
    for (int i = 0; i < sessions; i++) {
      returns[i] = process.logReturn(1, random);
      process.endSession();
    }
    return returns;
  }

  private static GjrGarchEstimate estimate(long seed) {
    return ESTIMATES.computeIfAbsent(
        seed, s -> new GjrGarchEstimator().estimate(simulatedReturns(s, SESSIONS)));
  }

  // Tolerancias de #323: unas 4 veces el error estándar asintótico aproximado con 20.000 sesiones
  // (α 0,005; β 0,010; γ 0,008; persistencia 0,004; ν 0,23; volatilidad 0,010). La deriva no
  // admite más precisión: su error es 0,25/√79 años ≈ 0,028.
  @ParameterizedTest
  @ValueSource(longs = {42, 7})
  void recovers_the_known_parameters(long seed) {
    GjrGarchParameters estimated = estimate(seed).parameters();

    SoftAssertions.assertSoftly(softly -> {
      softly.assertThat(estimated.alpha()).as("alpha").isCloseTo(TRUTH.alpha(), within(0.025));
      softly.assertThat(estimated.beta()).as("beta").isCloseTo(TRUTH.beta(), within(0.045));
      softly.assertThat(estimated.gamma()).as("gamma").isCloseTo(TRUTH.gamma(), within(0.040));
      softly
          .assertThat(estimated.persistence())
          .as("persistence")
          .isCloseTo(TRUTH.persistence(), within(0.020));
      softly
          .assertThat(estimated.degreesOfFreedom())
          .as("degreesOfFreedom")
          .isCloseTo(TRUTH.degreesOfFreedom(), within(1.0));
      softly
          .assertThat(estimated.longRunVolatility())
          .as("longRunVolatility")
          .isCloseTo(TRUTH.longRunVolatility(), within(0.04));
      softly
          .assertThat(estimated.annualDrift())
          .as("annualDrift")
          .isCloseTo(TRUTH.annualDrift(), within(0.12));
    });
  }

  // Si esto pasa y la recuperación no, el fallo es ruido de muestreo y no del optimizador.
  @ParameterizedTest
  @ValueSource(longs = {42, 7})
  void the_estimate_is_at_least_as_likely_as_the_truth(long seed) {
    double truth = GjrGarchFilter.of(simulatedReturns(seed, SESSIONS), TRUTH).logLikelihood();

    assertThat(estimate(seed).logLikelihood()).isGreaterThanOrEqualTo(truth - 1e-6);
  }
}
