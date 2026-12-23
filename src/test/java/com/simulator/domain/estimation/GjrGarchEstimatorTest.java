package com.simulator.domain.estimation;

import static com.simulator.domain.estimation.GjrGarchRecoveryTest.TRUTH;
import static com.simulator.domain.estimation.GjrGarchRecoveryTest.simulatedReturns;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.statistics.Moments;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class GjrGarchEstimatorTest {

  private static final int MIN_RETURNS = 251;
  private static final String NOT_CONVERGED =
      "La estimación del modelo no converge con las sesiones disponibles."
          + " Prueba con otro periodo o con el modelo Browniano.";

  private final GjrGarchEstimator estimator = new GjrGarchEstimator();

  @Test
  void estimates_with_the_minimum_history() {
    double[] returns = simulatedReturns(42, MIN_RETURNS);

    GjrGarchEstimate estimate = estimator.estimate(returns);

    // MIN_SESSIONS cuenta velas: una más que rendimientos.
    assertThat(GjrGarchEstimator.MIN_SESSIONS).isEqualTo(MIN_RETURNS + 1);
    assertThat(estimate.sessions()).isEqualTo(MIN_RETURNS);
    assertThat(estimate.nextDailyVariance()).isPositive().isFinite();
    assertThat(estimate.logLikelihood())
        .isGreaterThanOrEqualTo(GjrGarchFilter.of(returns, TRUTH).logLikelihood() - 1e-6);
  }

  @Test
  void handles_returns_without_memory() {
    GeometricBrownianMotion process = new GeometricBrownianMotion(0.08, 0.25);
    RandomProvider random = new SeededRandomProvider(42);
    double[] returns =
        Stream.generate(() -> process.logReturn(1, random))
            .limit(1_000)
            .mapToDouble(Double::doubleValue)
            .toArray();

    GjrGarchEstimate estimate = estimator.estimate(returns);

    double sampleVolatility =
        Math.sqrt(
            GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR
                * Moments.of(returns).sampleVariance());
    assertThat(estimate.parameters().longRunVolatility())
        .isCloseTo(sampleVolatility, withinPercentage(10));
  }

  @Test
  void reports_the_fit() {
    double[] returns = simulatedReturns(7, 600);

    GjrGarchEstimate estimate = estimator.estimate(returns);

    GjrGarchFilter filter = GjrGarchFilter.of(returns, estimate.parameters());
    assertThat(estimate.sessions()).isEqualTo(600);
    assertThat(estimate.logLikelihood()).isEqualTo(filter.logLikelihood());
    assertThat(estimate.nextDailyVariance()).isEqualTo(filter.nextDailyVariance());
  }

  @Test
  void same_returns_same_estimate() {
    double[] returns = simulatedReturns(42, 600);
    double[] original = returns.clone();

    GjrGarchEstimate first = estimator.estimate(returns);
    GjrGarchEstimate second = new GjrGarchEstimator().estimate(returns);

    assertThat(second).isEqualTo(first);
    assertThat(returns).containsExactly(original);
  }

  // Sin reacción a los choques positivos y con mucha a los negativos, la búsqueda prueba puntos con
  // gamma >= 1, que hay que descartar sin abortar la estimación.
  @Test
  void discards_candidates_with_gamma_out_of_range() {
    GjrGarchParameters strongLeverage = new GjrGarchParameters(0.08, 0.25, 0.0, 0.5, 0.9, 6);
    double[] returns = simulatedReturns(strongLeverage, 42, 600);

    GjrGarchEstimate estimate = estimator.estimate(returns);

    assertThat(estimate.parameters().gamma()).isBetween(0.5, 1.0);
    assertThat(estimate.logLikelihood())
        .isGreaterThanOrEqualTo(GjrGarchFilter.of(returns, strongLeverage).logLikelihood() - 1e-6);
  }

  // 0,001 no es exacto en binario: la media deja un ruido de redondeo que no es dispersión.
  @ParameterizedTest
  @ValueSource(doubles = {0, 0.001})
  void fails_without_dispersion(double dailyReturn) {
    double[] returns = new double[300];
    Arrays.fill(returns, dailyReturn);

    assertThatThrownBy(() -> estimator.estimate(returns))
        .isInstanceOf(EstimationFailedException.class)
        .hasMessage(NOT_CONVERGED);
  }

  @Test
  void fails_when_the_optimizer_does_not_converge() {
    double[] returns = simulatedReturns(42, 600);

    assertThatThrownBy(() -> new GjrGarchEstimator(10).estimate(returns))
        .isInstanceOf(EstimationFailedException.class)
        .hasMessage(NOT_CONVERGED);
  }

  static Stream<double[]> invalidReturns() {
    return Stream.of(
        simulatedReturns(42, MIN_RETURNS - 1),
        withValueAt(Double.NaN, 100),
        withValueAt(Double.POSITIVE_INFINITY, 0));
  }

  private static double[] withValueAt(double value, int index) {
    double[] returns = simulatedReturns(42, 300);
    returns[index] = value;
    return returns;
  }

  @ParameterizedTest
  @MethodSource("invalidReturns")
  void rejects_too_few_or_non_finite_returns(double[] returns) {
    assertThatIllegalArgumentException().isThrownBy(() -> estimator.estimate(returns));
  }
}
