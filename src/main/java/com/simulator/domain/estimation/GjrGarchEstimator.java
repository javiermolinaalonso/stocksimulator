package com.simulator.domain.estimation;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.statistics.Moments;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

public final class GjrGarchEstimator {

  public static final int MIN_SESSIONS = 252;

  private static final int DEFAULT_MAX_EVALUATIONS = 10_000;
  private static final double VALUE_TOLERANCE = 1e-8;
  private static final double POINT_TOLERANCE = 1e-6;
  private static final double[] STARTING_PERSISTENCES = {0.95, 0.80};
  private static final double[] STEPS = {0.5, 0.5, 1, 0.5, 0.5, 0.5};

  private final NelderMead optimizer;

  public GjrGarchEstimator() {
    this(DEFAULT_MAX_EVALUATIONS);
  }

  public GjrGarchEstimator(int maxEvaluations) {
    this.optimizer = new NelderMead(maxEvaluations, VALUE_TOLERANCE, POINT_TOLERANCE);
  }

  public GjrGarchEstimate estimate(double[] returns) {
    requireValid(returns);
    Moments moments = Moments.of(returns);
    if (!Moments.hasDispersion(moments.sampleStandardDeviation())) {
      throw new EstimationFailedException();
    }
    SearchSpace space = SearchSpace.of(moments);
    ToDoubleFunction<double[]> negativeLogLikelihood =
        point ->
            space
                .parameters(point)
                .map(parameters -> -GjrGarchFilter.of(returns, parameters).logLikelihood())
                .orElse(Double.POSITIVE_INFINITY);
    // Nelder-Mead es local: partir de dos persistencias reduce el riesgo de un máximo secundario.
    Minimum best =
        Arrays.stream(STARTING_PERSISTENCES)
            .mapToObj(persistence ->
                optimizer.minimize(negativeLogLikelihood, space.start(persistence), STEPS))
            .filter(Minimum::converged)
            .min(Comparator.comparingDouble(Minimum::value))
            .orElseThrow(EstimationFailedException::new);
    GjrGarchParameters parameters = space.parameters(best.point()).orElseThrow();
    GjrGarchFilter filter = GjrGarchFilter.of(returns, parameters);
    return new GjrGarchEstimate(
        parameters, filter.nextDailyVariance(), filter.logLikelihood(), returns.length);
  }

  // MIN_SESSIONS cuenta velas y de n velas salen n − 1 rendimientos.
  private static void requireValid(double[] returns) {
    if (returns.length < MIN_SESSIONS - 1) {
      throw new IllegalArgumentException(
          "at least " + (MIN_SESSIONS - 1) + " returns are required: " + returns.length);
    }
    if (!Arrays.stream(returns).allMatch(Double::isFinite)) {
      throw new IllegalArgumentException("returns must be finite");
    }
  }

  // Cambio de variables a un espacio sin restricciones. Componentes: deriva / σ muestral,
  // volatilidad de largo plazo, persistencia, reparto de α y γ/2 frente a β (softmax) y ν. Acotar
  // σ evita que se dispare cuando la persistencia roza 1, donde no es identificable.
  private record SearchSpace(double sampleDrift, double sampleVolatility) {

    private static final double VOLATILITY_RANGE = 4;
    private static final double MAX_PERSISTENCE = 0.999;
    private static final double MIN_DEGREES_OF_FREEDOM = 2.05;
    private static final double MAX_DEGREES_OF_FREEDOM = 100;
    private static final double STARTING_ALPHA = 0.05;
    private static final double STARTING_GAMMA = 0.05;
    private static final double STARTING_DEGREES_OF_FREEDOM = 8;

    static SearchSpace of(Moments daily) {
      double tradingDays = GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
      double annualVariance = tradingDays * daily.sampleVariance();
      // E[r] = μ/252 − E[σ²]/2: la media de log-rendimientos necesita la corrección de Itô.
      return new SearchSpace(
          tradingDays * daily.mean() + 0.5 * annualVariance, Math.sqrt(annualVariance));
    }

    double[] start(double persistence) {
      double betaWeight = persistence - STARTING_ALPHA - STARTING_GAMMA / 2;
      return new double[] {
        sampleDrift / sampleVolatility,
        unbounded(sampleVolatility, minVolatility(), maxVolatility()),
        unbounded(persistence, 0, MAX_PERSISTENCE),
        Math.log(STARTING_ALPHA / betaWeight),
        Math.log(STARTING_GAMMA / 2 / betaWeight),
        unbounded(STARTING_DEGREES_OF_FREEDOM, MIN_DEGREES_OF_FREEDOM, MAX_DEGREES_OF_FREEDOM)
      };
    }

    // Vacío cuando γ >= 1: es lo único que GjrGarchParameters puede rechazar de este espacio.
    Optional<GjrGarchParameters> parameters(double[] point) {
      double persistence = bounded(point[2], 0, MAX_PERSISTENCE);
      // Restar el mayor exponente evita que exp desborde.
      double largest = Math.max(0, Math.max(point[3], point[4]));
      double alphaWeight = Math.exp(point[3] - largest);
      double halfGammaWeight = Math.exp(point[4] - largest);
      double betaWeight = Math.exp(-largest);
      double share = persistence / (alphaWeight + halfGammaWeight + betaWeight);
      double gamma = 2 * share * halfGammaWeight;
      if (gamma >= 1) {
        return Optional.empty();
      }
      return Optional.of(
          new GjrGarchParameters(
              point[0] * sampleVolatility,
              bounded(point[1], minVolatility(), maxVolatility()),
              share * alphaWeight,
              share * betaWeight,
              gamma,
              bounded(point[5], MIN_DEGREES_OF_FREEDOM, MAX_DEGREES_OF_FREEDOM)));
    }

    private double minVolatility() {
      return sampleVolatility / VOLATILITY_RANGE;
    }

    private double maxVolatility() {
      return sampleVolatility * VOLATILITY_RANGE;
    }

    private static double bounded(double x, double lower, double upper) {
      return lower + (upper - lower) / (1 + Math.exp(-x));
    }

    private static double unbounded(double value, double lower, double upper) {
      return Math.log((value - lower) / (upper - value));
    }
  }
}
