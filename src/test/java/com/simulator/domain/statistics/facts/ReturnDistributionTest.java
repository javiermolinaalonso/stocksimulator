package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.LogReturns;
import com.simulator.domain.statistics.Moments;
import com.simulator.domain.statistics.MomentsTest;
import com.simulator.domain.statistics.RealizedStatistics;
import com.simulator.support.TestCandles;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ReturnDistributionTest {

  // ln(e) y e − 1 calculados sobre cierres 100 y 100·e: error de redondeo ~1e-16.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static final List<List<Candle>> TWO_PATHS = TestCandles.simulated(2, 60);

  private static ReturnDistribution of(List<Candle> candles) {
    return ReturnDistribution.of(List.of(ReturnSeries.of(candles)));
  }

  private static double[] simpleReturns(List<Candle> candles) {
    return IntStream.range(1, candles.size())
        .mapToDouble(t -> candles.get(t).close() / candles.get(t - 1).close() - 1)
        .toArray();
  }

  // 10 cierres a 100 y 11 a 100·e: 19 rendimientos 0 y uno ln(e) ≈ 1. Media 0,05, desviación
  // muestral √(0,95/19) = √0,05 ≈ 0,224 y 3σ ≈ 0,67: solo el salto (|1 − 0,05| = 0,95) es cola.
  private static List<Candle> oneJump() {
    double[] closes = new double[21];
    Arrays.fill(closes, 0, 10, 100.0);
    Arrays.fill(closes, 10, 21, 100.0 * Math.E);
    return TestCandles.closingAt(closes);
  }

  private static Map<String, Double> metrics(ReturnDistribution distribution) {
    Map<String, Double> metrics = new LinkedHashMap<>();
    metrics.put("annualizedMean", distribution.annualizedMean());
    metrics.put("annualizedVolatility", distribution.annualizedVolatility());
    metrics.put("skewness", distribution.skewness());
    metrics.put("kurtosis", distribution.kurtosis());
    metrics.put("tailShare", distribution.tailShare());
    metrics.put("worstDay", distribution.worstDay());
    metrics.put("bestDay", distribution.bestDay());
    return metrics;
  }

  @Test
  void metrics_come_from_the_shared_formulas() {
    List<Candle> candles = TestCandles.simulated(1, 60).getFirst();
    Moments moments = Moments.of(LogReturns.of(candles));
    double[] simple = simpleReturns(candles);

    ReturnDistribution distribution = of(candles);

    assertThat(distribution.annualizedMean()).isEqualTo(252 * moments.mean());
    // La misma cifra, bit a bit, que la ficha de un ticker real.
    assertThat(distribution.annualizedVolatility())
        .isEqualTo(RealizedStatistics.annualizedVolatility(candles).getAsDouble());
    assertThat(distribution.skewness()).isEqualTo(moments.skewness());
    assertThat(distribution.kurtosis()).isEqualTo(moments.kurtosis());
    // Decisión del usuario en #86: peor y mejor día en rendimiento simple, no logarítmico.
    assertThat(distribution.worstDay()).isEqualTo(DoubleStream.of(simple).min().orElseThrow());
    assertThat(distribution.bestDay()).isEqualTo(DoubleStream.of(simple).max().orElseThrow());
  }

  @Test
  void share_of_days_beyond_three_sigma() {
    ReturnDistribution distribution = of(oneJump());

    assertThat(distribution.tailShare()).isEqualTo(1.0 / 20);
    assertThat(distribution.worstDay()).isEqualTo(0.0);
    // Rendimiento simple del salto: 100·e / 100 − 1 = e − 1, no ln(e) = 1.
    assertThat(distribution.bestDay()).isCloseTo(Math.E - 1, TOLERANCE);
  }

  @Test
  void histogram_of_returns_with_its_normal() {
    List<Candle> candles = oneJump();
    double[] returns = LogReturns.of(candles);
    Moments moments = Moments.of(returns);

    FrequencyHistogram histogram = of(candles).histogram();

    // n = 20 → ⌈√20⌉ = 5 tramos sobre [0, ln(e)]: 19 ceros en el primero y el salto en el último.
    assertThat(histogram.bins()).hasSize(5);
    assertThat(histogram.bins().getFirst().lower()).isEqualTo(0.0);
    assertThat(histogram.bins().getLast().upper()).isCloseTo(1.0, TOLERANCE);
    assertThat(histogram.bins())
        .extracting(FrequencyBin::share)
        .containsExactly(0.95, 0.0, 0.0, 0.0, 0.05);
    // La normal usa la media diaria de r y la desviación muestral de la sección.
    assertThat(histogram)
        .isEqualTo(
            FrequencyHistogram.of(
                List.of(returns), moments.mean(), moments.sampleStandardDeviation()));
  }

  @Test
  void normal_tail_share_constant() {
    // 2·(1 − Φ(3)): proporción de una normal más allá de ±3σ.
    assertThat(ReturnDistribution.NORMAL_TAIL_SHARE)
        .isCloseTo(0.0026997960632601866, within(1e-15));
  }

  static Stream<Arguments> notComputable() {
    return Stream.of(
        Arguments.of(
            "one candle",
            TestCandles.closingAt(100),
            Set.of(
                "annualizedMean",
                "annualizedVolatility",
                "skewness",
                "kurtosis",
                "tailShare",
                "worstDay",
                "bestDay")),
        Arguments.of(
            "two candles",
            TestCandles.closingAt(100, 110),
            Set.of("annualizedVolatility", "skewness", "kurtosis", "tailShare")),
        Arguments.of(
            "constant closes",
            TestCandles.flat(10, 100),
            Set.of("skewness", "kurtosis", "tailShare")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("notComputable")
  void not_computable_metrics_are_nan(String label, List<Candle> candles, Set<String> undefined) {
    ReturnDistribution distribution = of(candles);

    metrics(distribution)
        .forEach((name, value) -> {
          if (undefined.contains(name)) {
            assertThat(value).as(name).isNaN();
          } else {
            assertThat(value).as(name).isFinite();
          }
        });
    if (candles.size() == 1) {
      assertThat(distribution.histogram().bins()).isEmpty();
    } else {
      assertThat(distribution.histogram().bins())
          .isNotEmpty()
          .allSatisfy(bin -> assertThat(bin.normalShare()).isNaN());
    }
  }

  private static void assertShapeAndNormalNotComputable(ReturnDistribution distribution) {
    assertThat(distribution.skewness()).as("skewness").isNaN();
    assertThat(distribution.kurtosis()).as("kurtosis").isNaN();
    assertThat(distribution.tailShare()).as("tailShare").isNaN();
    assertThat(distribution.histogram().bins())
        .isNotEmpty()
        .allSatisfy(bin -> assertThat(bin.normalShare()).as("normalShare").isNaN());
  }

  @Test
  void rounding_noise_is_not_computable() {
    // CA-9: desviación cero salvo redondeo. Hoy da asimetría y curtosis espurias, una cola muy
    // por encima del 0,27 % y una normal de anchura ~1e-17.
    List<Candle> candles = MomentsTest.exponentialTrend();
    MomentsTest.assertOnlyRoundingNoise(LogReturns.of(candles));

    ReturnDistribution distribution = of(candles);

    assertShapeAndNormalNotComputable(distribution);
    assertThat(distribution.annualizedMean()).isCloseTo(252 * MomentsTest.DAILY_TREND, TOLERANCE);
    // La volatilidad sigue saliendo de RealizedStatistics, bit a bit, aunque sea diminuta.
    assertThat(distribution.annualizedVolatility())
        .isEqualTo(RealizedStatistics.annualizedVolatility(candles).getAsDouble())
        .isLessThan(1e-12);
    assertThat(distribution.worstDay()).isFinite();
    assertThat(distribution.bestDay()).isFinite();
  }

  @Test
  void zero_volatility_simulation_is_not_computable() {
    // La reproducción de #95: asimetría −1,57, curtosis 14,33 y cola 6,8 % con volatilidad 0.
    List<Candle> candles = MomentsTest.zeroVolatilityPath();
    MomentsTest.assertOnlyRoundingNoise(LogReturns.of(candles));

    ReturnDistribution distribution = of(candles);

    assertShapeAndNormalNotComputable(distribution);
    assertThat(distribution.annualizedMean()).isFinite();
    assertThat(distribution.annualizedVolatility()).isFinite().isLessThan(1e-12);
  }

  @Test
  void small_real_variation_is_computable() {
    // Rendimientos 0,0003 ± ~1e-9: ocho órdenes por debajo de una desviación realista, pero tres
    // por encima de la cota de 1e-12, así que todo sigue siendo calculable.
    double[] returns = MomentsTest.smallRealVariation(17, 59, 1e-9);
    double[] closes = new double[returns.length + 1];
    closes[0] = 100;
    for (int t = 0; t < returns.length; t++) {
      closes[t + 1] = closes[t] * Math.exp(returns[t]);
    }

    ReturnDistribution distribution = of(TestCandles.closingAt(closes));

    assertThat(distribution.skewness()).as("skewness").isFinite();
    assertThat(distribution.kurtosis()).as("kurtosis").isFinite();
    assertThat(distribution.tailShare()).as("tailShare").isFinite();
    assertThat(distribution.histogram().bins())
        .isNotEmpty()
        .allSatisfy(bin -> assertThat(bin.normalShare()).as("normalShare").isFinite());
  }

  @Test
  void zero_deviation_gives_zero_volatility() {
    ReturnDistribution distribution = of(TestCandles.flat(10, 100));

    assertThat(distribution.annualizedVolatility()).isZero();
    assertThat(distribution.annualizedMean()).isZero();
    assertThat(distribution.worstDay()).isZero();
    assertThat(distribution.bestDay()).isZero();
  }

  @Test
  void short_series_keeps_what_it_can_compute() {
    // Dos velas: un único rendimiento de 100 a 110.
    ReturnDistribution distribution = of(TestCandles.closingAt(100, 110));

    assertThat(distribution.annualizedMean()).isEqualTo(252 * Math.log(110.0 / 100));
    assertThat(distribution.worstDay()).isCloseTo(0.1, TOLERANCE);
    assertThat(distribution.bestDay()).isCloseTo(0.1, TOLERANCE);
    assertThat(distribution.histogram().bins()).hasSize(1);
    assertThat(distribution.histogram().bins().getFirst().share()).isEqualTo(1.0);
  }

  @Test
  void mean_of_paths_averages_each_metric() {
    ReturnSeries first = ReturnSeries.of(TWO_PATHS.get(0));
    ReturnSeries second = ReturnSeries.of(TWO_PATHS.get(1));
    Map<String, Double> one = metrics(ReturnDistribution.of(List.of(first)));
    Map<String, Double> two = metrics(ReturnDistribution.of(List.of(second)));
    Moments firstMoments = Moments.of(first.returns());
    Moments secondMoments = Moments.of(second.returns());

    ReturnDistribution mean = ReturnDistribution.of(List.of(first, second));

    metrics(mean)
        .forEach((name, value) ->
            assertThat(value).as(name).isEqualTo((one.get(name) + two.get(name)) / 2));
    // Bordes comunes sobre los rendimientos de los dos caminos juntos; la normal con la media
    // diaria y la desviación promediadas.
    assertThat(mean.histogram())
        .isEqualTo(
            FrequencyHistogram.of(
                List.of(first.returns(), second.returns()),
                (firstMoments.mean() + secondMoments.mean()) / 2,
                (firstMoments.sampleStandardDeviation() + secondMoments.sampleStandardDeviation())
                    / 2));
  }

  @Test
  void single_path_is_the_report_of_that_path() {
    ReturnSeries first = ReturnSeries.of(TWO_PATHS.get(0));

    assertThat(ReturnDistribution.of(List.of(first))).isEqualTo(of(TWO_PATHS.get(0)));
    assertThat(ReturnDistribution.of(List.of(first))).isInstanceOf(FactSection.class);
  }

  @Test
  void is_deterministic() {
    List<ReturnSeries> paths = TWO_PATHS.stream().map(ReturnSeries::of).toList();

    assertThat(ReturnDistribution.of(paths)).isEqualTo(ReturnDistribution.of(paths));
  }
}
