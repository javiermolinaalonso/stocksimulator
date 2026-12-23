package com.simulator.domain.estimation;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchParameters;

public record GjrGarchFilter(double logLikelihood, double nextDailyVariance) {

  public static GjrGarchFilter of(double[] returns, GjrGarchParameters parameters) {
    if (returns.length == 0) {
      throw new IllegalArgumentException("returns must not be empty");
    }
    double dailyDrift =
        parameters.annualDrift() / GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;
    double degreesOfFreedom = parameters.degreesOfFreedom();
    // Densidad de la t reescalada a varianza 1 (la de StudentTInnovation): de ahí nu - 2.
    double scale = degreesOfFreedom - 2;
    double exponent = (degreesOfFreedom + 1) / 2;
    double logNormalizer =
        LogGamma.of(exponent) - LogGamma.of(degreesOfFreedom / 2) - 0.5 * Math.log(Math.PI * scale);

    // Arranca como GjrGarchProcess, no en la varianza muestral: esta haría depender cada término
    // de rendimientos posteriores.
    double variance = parameters.dailyLongRunVariance();
    double logLikelihood = 0;
    for (double dailyReturn : returns) {
      if (!Double.isFinite(dailyReturn)) {
        throw new IllegalArgumentException("returns must be finite");
      }
      // Inversa de GjrGarchProcess.logReturn, incluida la corrección de Itô −σ²/2.
      double shock = dailyReturn - dailyDrift + 0.5 * variance;
      logLikelihood +=
          logNormalizer
              - 0.5 * Math.log(variance)
              - exponent * Math.log1p(shock * shock / (scale * variance));
      variance = parameters.nextVariance(variance, shock);
    }
    return new GjrGarchFilter(logLikelihood, variance);
  }
}
