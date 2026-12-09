package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.Correlation;
import com.simulator.domain.statistics.Moments;
import com.simulator.support.TestCandles;
import java.util.List;
import java.util.stream.Stream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class GapsAndVolumeTest {

  // Gaps de orden 0,1 calculados con un cociente y una resta: error de redondeo ~1e-16.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static final List<List<Candle>> TWO_PATHS = TestCandles.simulated(2, 60);

  // Factores de cierre con |ln f| creciente (≈ 0,010; 0,020; 0,030; 0,041; 0,049; 0,062; 0,073)
  // y volumen creciente con ellos; la apertura es el cierre anterior (gap 0).
  private static final double[] FACTORS = {1.01, 0.98, 1.03, 0.96, 1.05, 0.94, 1.075};

  private static List<Candle> volumeFollowingMoves(double volumeStep, int candles) {
    double[][] rows = new double[candles][];
    double close = 100;
    rows[0] = new double[] {close, close, volumeStep};
    for (int t = 1; t < candles; t++) {
      double open = close;
      close = open * FACTORS[t - 1];
      rows[t] = new double[] {open, close, volumeStep * (t + 1)};
    }
    return TestCandles.openCloseVolume(rows);
  }

  private static GapsAndVolume of(List<Candle> candles) {
    return GapsAndVolume.of(List.of(ReturnSeries.of(candles)));
  }

  @Test
  void gap_statistics() {
    // Gaps [0,02; −0,1]: media −0,04, desvíos ±0,06, varianza muestral 0,0072 y, con n = 2,
    // m4 / m2² = 0,06⁴ / (0,06²)² = 1.
    GapsAndVolume section = of(ReturnSeriesTest.THREE_CANDLES);

    assertThat(section.gapMean()).isCloseTo(-0.04, TOLERANCE);
    assertThat(section.gapStandardDeviation()).isCloseTo(0.08485281374238571, TOLERANCE);
    assertThat(section.gapStandardDeviation()).isCloseTo(Math.sqrt(0.0072), TOLERANCE);
    assertThat(section.gapKurtosis()).isCloseTo(1.0, TOLERANCE);
  }

  @Test
  void gap_histogram_uses_the_shared_histogram() {
    ReturnSeries series = ReturnSeries.of(ReturnSeriesTest.THREE_CANDLES);
    Moments moments = Moments.of(series.gaps());

    GapsAndVolume section = GapsAndVolume.of(List.of(series));

    assertThat(section.gapHistogram())
        .isEqualTo(
            FrequencyHistogram.of(
                List.of(series.gaps()), moments.mean(), moments.sampleStandardDeviation()));
  }

  @Test
  void volume_correlates_with_absolute_returns() {
    ReturnSeries series = ReturnSeries.of(volumeFollowingMoves(1000, 8));

    double correlation = GapsAndVolume.of(List.of(series)).volumeCorrelation();

    assertThat(correlation).isGreaterThan(0.9);
    assertThat(correlation)
        .isEqualTo(Correlation.pearson(series.volumes(), series.absoluteReturns()));
  }

  static Stream<Arguments> undefinedVolumeCorrelation() {
    return Stream.of(
        // Un índice sin volumen: serie constante, 0/0.
        Arguments.of("constant volume", volumeFollowingMoves(0, 8)),
        // 5 velas = 4 rendimientos, por debajo de Correlation.MIN_PAIRS.
        Arguments.of("fewer than five returns", volumeFollowingMoves(1000, 5)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("undefinedVolumeCorrelation")
  void volume_correlation_is_undefined(String label, List<Candle> candles) {
    assertThat(of(candles).volumeCorrelation()).isNaN();
  }

  @Test
  void short_series_has_undefined_gap_statistics() {
    GapsAndVolume single = of(TestCandles.closingAt(100));
    GapsAndVolume two =
        of(TestCandles.openCloseVolume(new double[][] {{100, 100, 1}, {110, 110, 2}}));

    assertThat(single.gapMean()).isNaN();
    assertThat(single.gapStandardDeviation()).isNaN();
    assertThat(single.gapKurtosis()).isNaN();
    assertThat(single.volumeCorrelation()).isNaN();
    assertThat(single.gapHistogram().bins()).isEmpty();
    assertThat(two.gapMean()).isCloseTo(0.1, TOLERANCE);
    assertThat(two.gapStandardDeviation()).isNaN();
    assertThat(two.gapKurtosis()).isNaN();
  }

  @Test
  void zero_gap_deviation() {
    // Apertura = cierre anterior en todas las velas: todos los gaps son 0.
    GapsAndVolume section = of(volumeFollowingMoves(1000, 8));

    assertThat(section.gapMean()).isZero();
    assertThat(section.gapStandardDeviation()).isZero();
    assertThat(section.gapKurtosis()).isNaN();
    assertThat(section.gapHistogram().bins())
        .allSatisfy(bin -> assertThat(bin.normalShare()).isNaN());
  }

  @Test
  void mean_of_paths() {
    ReturnSeries first = ReturnSeries.of(TWO_PATHS.get(0));
    ReturnSeries second = ReturnSeries.of(TWO_PATHS.get(1));
    GapsAndVolume one = GapsAndVolume.of(List.of(first));
    GapsAndVolume two = GapsAndVolume.of(List.of(second));
    Moments firstMoments = Moments.of(first.gaps());
    Moments secondMoments = Moments.of(second.gaps());

    GapsAndVolume mean = GapsAndVolume.of(List.of(first, second));

    assertThat(mean.gapMean()).isEqualTo((one.gapMean() + two.gapMean()) / 2);
    assertThat(mean.gapStandardDeviation())
        .isEqualTo((one.gapStandardDeviation() + two.gapStandardDeviation()) / 2);
    assertThat(mean.gapKurtosis()).isEqualTo((one.gapKurtosis() + two.gapKurtosis()) / 2);
    assertThat(mean.volumeCorrelation())
        .isEqualTo((one.volumeCorrelation() + two.volumeCorrelation()) / 2);
    assertThat(mean.gapHistogram())
        .isEqualTo(
            FrequencyHistogram.of(
                List.of(first.gaps(), second.gaps()),
                (firstMoments.mean() + secondMoments.mean()) / 2,
                (firstMoments.sampleStandardDeviation() + secondMoments.sampleStandardDeviation())
                    / 2));
  }

  @Test
  void is_a_fact_section() {
    assertThat(of(ReturnSeriesTest.THREE_CANDLES)).isInstanceOf(FactSection.class);
  }

  @Test
  void is_deterministic() {
    List<ReturnSeries> paths = TWO_PATHS.stream().map(ReturnSeries::of).toList();

    assertThat(GapsAndVolume.of(paths)).isEqualTo(GapsAndVolume.of(paths));
  }
}
