package com.simulator.domain.statistics.facts;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.statistics.Moments;
import com.simulator.domain.statistics.RealizedStatistics;
import java.util.Arrays;
import java.util.List;
import java.util.stream.DoubleStream;

public record ReturnDistribution(
    double annualizedMean,
    double annualizedVolatility,
    double skewness,
    double kurtosis,
    double tailShare,
    double worstDay,
    double bestDay,
    FrequencyHistogram histogram)
    implements FactSection {

  // 2·(1 − Φ(3)): cuota de una normal más allá de ±3σ. Constante porque el JDK no trae erf.
  public static final double NORMAL_TAIL_SHARE = 0.0026997960632601866;

  private static final int TRADING_DAYS_PER_YEAR =
      GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;

  private static final double TAIL_SIGMAS = 3;

  public static ReturnDistribution of(List<ReturnSeries> paths) {
    List<PathMetrics> metrics = paths.stream().map(PathMetrics::of).toList();
    return new ReturnDistribution(
        PathAverages.mean(metrics, PathMetrics::annualizedMean),
        PathAverages.mean(metrics, PathMetrics::annualizedVolatility),
        PathAverages.mean(metrics, path -> path.moments().skewness()),
        PathAverages.mean(metrics, path -> path.moments().kurtosis()),
        PathAverages.mean(metrics, PathMetrics::tailShare),
        PathAverages.mean(metrics, PathMetrics::worstDay),
        PathAverages.mean(metrics, PathMetrics::bestDay),
        FrequencyHistogram.of(
            paths.stream().map(ReturnSeries::returns).toList(),
            PathAverages.mean(metrics, path -> path.moments().mean()),
            PathAverages.mean(metrics, path -> path.moments().sampleStandardDeviation())));
  }

  private record PathMetrics(
      Moments moments,
      double annualizedVolatility,
      double tailShare,
      double worstDay,
      double bestDay) {

    // Peor y mejor día en rendimiento simple por decisión del usuario en #86; el resto de la
    // sección es logarítmica.
    static PathMetrics of(ReturnSeries path) {
      double[] returns = path.returns();
      Moments moments = Moments.of(returns);
      double[] simpleReturns = path.simpleReturns();
      return new PathMetrics(
          moments,
          RealizedStatistics.annualizedVolatility(path.candles()).orElse(Double.NaN),
          tailShare(returns, moments),
          DoubleStream.of(simpleReturns).min().orElse(Double.NaN),
          DoubleStream.of(simpleReturns).max().orElse(Double.NaN));
    }

    double annualizedMean() {
      return TRADING_DAYS_PER_YEAR * moments.mean();
    }

    // Sin dispersión (desviación cero o de solo redondeo) o con desviación no calculable no hay
    // umbral de 3σ con sentido.
    private static double tailShare(double[] returns, Moments moments) {
      double deviation = moments.sampleStandardDeviation();
      if (!Moments.hasDispersion(deviation)) {
        return Double.NaN;
      }
      double threshold = TAIL_SIGMAS * deviation;
      long beyond =
          Arrays.stream(returns).filter(r -> Math.abs(r - moments.mean()) > threshold).count();
      return (double) beyond / returns.length;
    }
  }
}
