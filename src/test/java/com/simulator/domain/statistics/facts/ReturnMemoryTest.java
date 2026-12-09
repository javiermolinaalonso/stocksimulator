package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.Correlation;
import com.simulator.support.TestCandles;
import java.util.List;
import java.util.stream.IntStream;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReturnMemoryTest {

  // Los rendimientos se recuperan de cierres 100·exp(Σ r) con un log por vela: error ~1e-16.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static final List<List<Candle>> TWO_PATHS = TestCandles.simulated(2, 60);

  // Cierres c_t = 100·exp(Σ r) para que ln(c_t / c_{t−1}) devuelva los rendimientos pedidos.
  static List<Candle> fromReturns(double... returns) {
    double[] closes = new double[returns.length + 1];
    closes[0] = 100;
    double cumulative = 0;
    for (int t = 0; t < returns.length; t++) {
      cumulative += returns[t];
      closes[t + 1] = 100 * Math.exp(cumulative);
    }
    return TestCandles.closingAt(closes);
  }

  private static ReturnMemory of(List<Candle> candles) {
    return ReturnMemory.of(List.of(ReturnSeries.of(candles)));
  }

  @Test
  void constants() {
    assertThat(ReturnMemory.MAX_LAG).isEqualTo(20);
    assertThat(ReturnMemory.BAND_Z).isEqualTo(1.96);
  }

  @Test
  void autocorrelations_for_lags_one_to_twenty() {
    // 61 velas = 60 rendimientos: todos los retardos tienen al menos 40 pares.
    ReturnSeries series = ReturnSeries.of(TestCandles.simulated(1, 61).getFirst());

    ReturnMemory memory = ReturnMemory.of(List.of(series));

    assertThat(memory.returnAutocorrelations()).hasSize(20);
    assertThat(memory.absoluteAutocorrelations()).hasSize(20);
    for (int lag = 1; lag <= 20; lag++) {
      assertThat(memory.returnAutocorrelations().get(lag - 1))
          .as("r, lag %d", lag)
          .isEqualTo(Correlation.autocorrelation(series.returns(), lag));
      assertThat(memory.absoluteAutocorrelations().get(lag - 1))
          .as("|r|, lag %d", lag)
          .isEqualTo(Correlation.autocorrelation(series.absoluteReturns(), lag));
    }
  }

  @Test
  void trend_has_positive_first_lag() {
    // Desvíos ±0,5·[1, 3, 5]·0,01: Σ d_t·d_{t+1} = 8,75e-4 y Σ d² = 17,5e-4 → 0,5.
    ReturnMemory memory = of(fromReturns(0.01, 0.02, 0.03, 0.04, 0.05, 0.06));

    assertThat(memory.returnAutocorrelations().getFirst()).isCloseTo(0.5, TOLERANCE);
    // CA-9: con 6 rendimientos el retardo 2 solo tiene 4 pares.
    assertThat(memory.returnAutocorrelations().subList(1, 20)).allMatch(value -> value.isNaN());
  }

  @Test
  void alternating_returns() {
    // Cierres 100 y 200 alternos (r = ±ln 2) en lugar de ±0,01: el cociente y su inverso son
    // exactos, así que |r| es constante bit a bit y su autocorrelación es 0/0. Con ±0,01 un ulp de
    // diferencia daría una cifra espuria. La autocorrelación de r no depende de la escala.
    List<Candle> candles = TestCandles.closingAt(100, 200, 100, 200, 100, 200, 100);
    assertThat(ReturnSeries.of(candles).absoluteReturns()).containsOnly(Math.log(2));

    ReturnMemory memory = of(candles);

    // Media 0: cinco productos −a² sobre seis cuadrados a² → −5/6.
    assertThat(memory.returnAutocorrelations().getFirst()).isCloseTo(-5.0 / 6, TOLERANCE);
    assertThat(memory.absoluteAutocorrelations()).allMatch(value -> value.isNaN());
  }

  @Test
  void band_is_196_over_root_n() {
    assertThat(of(fromReturns(0.01, 0.02, 0.03, 0.04, 0.05, 0.06)).band())
        .isCloseTo(0.8001666493091716, TOLERANCE)
        .isCloseTo(1.96 / Math.sqrt(6), TOLERANCE);
  }

  @Test
  void no_returns_leave_everything_undefined() {
    ReturnMemory memory = of(TestCandles.closingAt(100));

    assertThat(memory.band()).isNaN();
    assertThat(memory.returnAutocorrelations()).hasSize(20).allMatch(value -> value.isNaN());
    assertThat(memory.absoluteAutocorrelations()).hasSize(20).allMatch(value -> value.isNaN());
  }

  // CA-9, retardo a retardo (decisión del usuario en #55): el retardo k necesita k + 5
  // rendimientos; los demás retardos se calculan.
  @ParameterizedTest(name = "n = {0}")
  @ValueSource(ints = {24, 25})
  void lag_twenty_needs_twenty_five_returns(int returns) {
    ReturnMemory memory = of(TestCandles.simulated(1, returns + 1).getFirst());

    assertThat(memory.returnAutocorrelations().get(18)).as("lag 19").isFinite();
    assertThat(memory.absoluteAutocorrelations().get(18)).as("|r| lag 19").isFinite();
    if (returns < 25) {
      assertThat(memory.returnAutocorrelations().get(19)).as("lag 20").isNaN();
      assertThat(memory.absoluteAutocorrelations().get(19)).as("|r| lag 20").isNaN();
    } else {
      assertThat(memory.returnAutocorrelations().get(19)).as("lag 20").isFinite();
      assertThat(memory.absoluteAutocorrelations().get(19)).as("|r| lag 20").isFinite();
    }
  }

  @Test
  void mean_of_paths_averages_each_lag() {
    ReturnSeries first = ReturnSeries.of(TWO_PATHS.get(0));
    ReturnSeries second = ReturnSeries.of(TWO_PATHS.get(1));
    ReturnMemory one = ReturnMemory.of(List.of(first));
    ReturnMemory two = ReturnMemory.of(List.of(second));

    ReturnMemory mean = ReturnMemory.of(List.of(first, second));

    IntStream.range(0, 20)
        .forEach(lag -> {
          assertThat(mean.returnAutocorrelations().get(lag))
              .as("r, lag %d", lag + 1)
              .isEqualTo(
                  (one.returnAutocorrelations().get(lag) + two.returnAutocorrelations().get(lag))
                      / 2);
          assertThat(mean.absoluteAutocorrelations().get(lag))
              .as("|r|, lag %d", lag + 1)
              .isEqualTo(
                  (one.absoluteAutocorrelations().get(lag)
                          + two.absoluteAutocorrelations().get(lag))
                      / 2);
        });
    // Mismo n en todos los caminos: la banda es la de cualquiera de ellos.
    assertThat(mean.band()).isEqualTo(one.band());
  }

  @Test
  void undefined_lag_in_one_path_makes_the_mean_undefined() {
    // Un camino plano tiene r y |r| constantes: todas sus autocorrelaciones son NaN.
    ReturnSeries flat = ReturnSeries.of(TestCandles.flat(60, 100));
    ReturnSeries simulated = ReturnSeries.of(TWO_PATHS.getFirst());

    ReturnMemory mean = ReturnMemory.of(List.of(simulated, flat));

    assertThat(mean.returnAutocorrelations()).allMatch(value -> value.isNaN());
    assertThat(mean.absoluteAutocorrelations()).allMatch(value -> value.isNaN());
  }

  @Test
  void is_a_fact_section() {
    assertThat(of(TWO_PATHS.getFirst())).isInstanceOf(FactSection.class);
  }

  @Test
  void is_deterministic() {
    List<ReturnSeries> paths = TWO_PATHS.stream().map(ReturnSeries::of).toList();

    assertThat(ReturnMemory.of(paths)).isEqualTo(ReturnMemory.of(paths));
  }
}
