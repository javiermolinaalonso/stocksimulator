package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.support.TestCandles;
import com.simulator.support.TestSimulations;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

// Pública porque CorrelationTest y ReturnDistributionTest comparten sus series de ruido de
// redondeo (#95); support/ quedaba fuera del alcance de la tarea.
public class MomentsTest {

  // Valores de orden 1 obtenidos con unas pocas sumas y una potencia: el error de redondeo queda
  // muy por debajo de 1e-12.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  public static final double DAILY_TREND = 0.0003;

  // El ruido de redondeo de ln(c_t / c_{t−1}) es de unos pocos ulp del cociente ≈ 1 (2,2e-16
  // cada uno); 1e-15 lo acota y queda tres órdenes por debajo de la cota de 1e-12 de #95.
  private static final double NOISE_RANGE = 1e-15;

  // Cierres 100·e^(0,0003·t), t = 0..59: los cocientes no son idénticos bit a bit, así que los
  // rendimientos son 0,0003 más un ruido de redondeo (#95). TestCandles.flat da 0 exacto.
  public static List<Candle> exponentialTrend() {
    return TestCandles.closingAt(
        IntStream.range(0, 60).mapToDouble(t -> 100 * Math.exp(DAILY_TREND * t)).toArray());
  }

  // La reproducción de #95: volatilidad anual 0 y deriva 0,08, una entrada válida de la API.
  public static List<Candle> zeroVolatilityPath() {
    SimulationConfig config =
        new SimulationConfig(
            "ZVOL",
            TestSimulations.START,
            60,
            1,
            TestSimulations.SEED,
            100.0,
            TestSimulations.gbm(0.08, 0.0));
    return TestSimulations.engine().simulatePath(config, 0).candles();
  }

  // Premisa de los tests de #95: la serie no es constante bit a bit, pero solo por redondeo.
  public static void assertOnlyRoundingNoise(double[] values) {
    double range =
        Arrays.stream(values).max().orElseThrow() - Arrays.stream(values).min().orElseThrow();
    assertThat(range).as("range of the series").isPositive().isLessThan(NOISE_RANGE);
  }

  // Serie con dispersión real, unos 1e-9 de desviación (tres órdenes sobre la cota de 1e-12),
  // alrededor de la tendencia diaria.
  public static double[] smallRealVariation(long seed, int n, double scale) {
    SeededRandomProvider random = new SeededRandomProvider(seed);
    double[] values = new double[n];
    for (int i = 0; i < n; i++) {
      values[i] = DAILY_TREND + scale * random.nextGaussian();
    }
    return values;
  }

  private static void assertShapeNotComputable(Moments moments) {
    assertThat(moments.skewness()).as("skewness").isNaN();
    assertThat(moments.kurtosis()).as("kurtosis").isNaN();
  }

  @Test
  void rounding_noise_has_no_shape() {
    double[] returns = LogReturns.of(exponentialTrend());
    assertOnlyRoundingNoise(returns);

    assertShapeNotComputable(Moments.of(returns));
  }

  @Test
  void rounding_noise_keeps_its_tiny_sample_variance() {
    // RealizedStatistics usa sampleVariance: tiene que seguir dando el valor diminuto actual, no 0
    // ni NaN, para que la volatilidad mostrada no cambie bit a bit.
    Moments moments = Moments.of(LogReturns.of(exponentialTrend()));

    assertThat(moments.mean()).isCloseTo(DAILY_TREND, TOLERANCE);
    assertThat(moments.sampleVariance()).isPositive().isFinite();
    assertThat(moments.sampleStandardDeviation()).isLessThan(NOISE_RANGE);
  }

  // 0,1 no es exacto en binario: la media de n copias no es 0,1 y las desviaciones salen ~1e-17,
  // todas iguales, que hoy dan asimetría ±1 y curtosis 1.
  @ParameterizedTest
  @CsvSource({"0.1, 10", "0.1, 3", "0.0003, 59"})
  void constant_with_an_inexact_mean_has_no_shape(double value, int count) {
    double[] values = new double[count];
    Arrays.fill(values, value);
    assertThat(Moments.mean(values)).as("premise: inexact mean").isNotEqualTo(value);

    Moments moments = Moments.of(values);

    assertThat(moments.sampleVariance()).isPositive().isLessThan(1e-30);
    assertShapeNotComputable(moments);
  }

  @Test
  void zero_volatility_simulation_has_no_shape() {
    double[] returns = LogReturns.of(zeroVolatilityPath());
    assertOnlyRoundingNoise(returns);

    assertShapeNotComputable(Moments.of(returns));
  }

  @ParameterizedTest
  @ValueSource(doubles = {1e-9, 1e-6})
  void small_real_variation_keeps_its_shape(double scale) {
    // Escalar y desplazar no cambia asimetría ni curtosis. Error relativo de las desviaciones:
    // ulp(3e-4) / 1e-9 ≈ 5e-11, así que 1e-6 de tolerancia es holgada.
    Moments unscaled = Moments.of(smallRealVariation(11, 1000, 1.0));
    Moments scaled = Moments.of(smallRealVariation(11, 1000, scale));

    assertThat(scaled.skewness()).isFinite().isCloseTo(unscaled.skewness(), within(1e-6));
    assertThat(scaled.kurtosis()).isFinite().isCloseTo(unscaled.kurtosis(), within(1e-6));
  }

  @Test
  void moments_of_a_skewed_sample() {
    // Desviaciones −3, −2, −1, 0, 6: Σd² = 50, Σd³ = 180, Σd⁴ = 1394.
    // m2 = 10, m3 = 36, m4 = 278,8 → asimetría 36 / 10^1,5 y curtosis 278,8 / 100.
    Moments moments = Moments.of(new double[] {1, 2, 3, 4, 10});

    assertThat(moments.count()).isEqualTo(5);
    assertThat(moments.mean()).isCloseTo(4.0, TOLERANCE);
    assertThat(moments.sampleVariance()).isCloseTo(12.5, TOLERANCE);
    assertThat(moments.sampleStandardDeviation()).isCloseTo(3.5355339059327378, TOLERANCE);
    assertThat(moments.skewness()).isCloseTo(1.1384199576606167, TOLERANCE);
    assertThat(moments.kurtosis()).isCloseTo(2.788, TOLERANCE);
  }

  @Test
  void moments_of_a_symmetric_sample() {
    // Σd² = 10, Σd⁴ = 34: m2 = 2, m4 = 6,8 → curtosis 6,8 / 4 = 1,7.
    Moments moments = Moments.of(new double[] {-2, -1, 0, 1, 2});

    assertThat(moments.mean()).isCloseTo(0.0, TOLERANCE);
    assertThat(moments.sampleVariance()).isCloseTo(2.5, TOLERANCE);
    assertThat(moments.skewness()).isCloseTo(0.0, TOLERANCE);
    assertThat(moments.kurtosis()).isCloseTo(1.7, TOLERANCE);
  }

  @Test
  void empty_sample_is_not_computable() {
    Moments moments = Moments.of(new double[0]);

    assertThat(moments.count()).isZero();
    assertThat(moments.mean()).isNaN();
    assertThat(moments.sampleVariance()).isNaN();
    assertThat(moments.sampleStandardDeviation()).isNaN();
    assertShapeNotComputable(moments);
  }

  @Test
  void single_value_has_mean_only() {
    Moments moments = Moments.of(new double[] {5});

    assertThat(moments.count()).isEqualTo(1);
    assertThat(moments.mean()).isEqualTo(5.0);
    assertThat(moments.sampleVariance()).isNaN();
    assertThat(moments.sampleStandardDeviation()).isNaN();
    assertShapeNotComputable(moments);
  }

  @Test
  void constant_sample_has_zero_deviation_and_no_shape() {
    // m2 = 0: asimetría y curtosis dividirían entre 0 (CA-9).
    Moments moments = Moments.of(new double[] {3, 3, 3});

    assertThat(moments.mean()).isEqualTo(3.0);
    assertThat(moments.sampleVariance()).isZero();
    assertThat(moments.sampleStandardDeviation()).isZero();
    assertShapeNotComputable(moments);
  }

  @Test
  void two_values_have_deviation_and_shape() {
    // Serie mínima con dispersión: d = ±1, m2 = 1, m3 = 0, m4 = 1 → varianza 2, curtosis 1.
    Moments moments = Moments.of(new double[] {1, 3});

    assertThat(moments.sampleVariance()).isCloseTo(2.0, TOLERANCE);
    assertThat(moments.sampleStandardDeviation()).isCloseTo(Math.sqrt(2.0), TOLERANCE);
    assertThat(moments.skewness()).isCloseTo(0.0, TOLERANCE);
    assertThat(moments.kurtosis()).isCloseTo(1.0, TOLERANCE);
  }

  @Test
  void gaussian_sample_has_normal_shape() {
    // Errores típicos con n = 200 000: √(6/n) = 0,0055 en la asimetría y √(24/n) = 0,011 en la
    // curtosis; las tolerancias son unos 5 errores típicos. La curtosis no es en exceso: vale 3.
    SeededRandomProvider random = new SeededRandomProvider(42);
    double[] values = new double[200_000];
    for (int i = 0; i < values.length; i++) {
      values[i] = random.nextGaussian();
    }

    Moments moments = Moments.of(values);

    assertThat(moments.skewness()).isCloseTo(0.0, within(0.03));
    assertThat(moments.kurtosis()).isCloseTo(3.0, within(0.05));
  }

  @Test
  void does_not_modify_the_input() {
    double[] values = {10, 1, 4, 3, 2};
    double[] copy = values.clone();

    Moments.of(values);

    assertThat(values).containsExactly(copy);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void non_finite_value_makes_dispersion_and_shape_not_computable(double nonFinite) {
    // Sin validación propia: la aritmética IEEE propaga el valor y d = ∞ − ∞ da NaN.
    Moments moments = Moments.of(new double[] {1, nonFinite, 2});

    assertThat(moments.count()).isEqualTo(3);
    assertThat(Double.isFinite(moments.mean())).isFalse();
    assertThat(moments.sampleVariance()).isNaN();
    assertThat(moments.sampleStandardDeviation()).isNaN();
    assertShapeNotComputable(moments);
  }
}
