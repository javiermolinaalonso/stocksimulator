package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.model.Candle;
import com.simulator.domain.statistics.Correlation;
import com.simulator.support.TestCandles;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LeverageEffectTest {

  private static final List<List<Candle>> TWO_PATHS = TestCandles.simulated(2, 60);

  private static LeverageEffect of(List<Candle> candles) {
    return LeverageEffect.of(List.of(ReturnSeries.of(candles)));
  }

  @Test
  void max_lag_is_ten() {
    assertThat(LeverageEffect.MAX_LAG).isEqualTo(10);
  }

  @Test
  void correlations_for_lags_one_to_ten() {
    ReturnSeries series = ReturnSeries.of(TestCandles.simulated(1, 61).getFirst());
    double[] returns = series.returns();
    double[] absolute = series.absoluteReturns();
    int n = returns.length;

    LeverageEffect leverage = LeverageEffect.of(List.of(series));

    assertThat(leverage.correlations()).hasSize(10);
    for (int k = 1; k <= 10; k++) {
      // Pearson sobre los n − k pares (r_t, |r_{t+k}|), con la media de cada subserie.
      assertThat(leverage.correlations().get(k - 1))
          .as("k = %d", k)
          .isEqualTo(
              Correlation.pearson(
                  Arrays.copyOfRange(returns, 0, n - k), Arrays.copyOfRange(absolute, k, n)));
    }
  }

  @Test
  void falls_followed_by_large_moves_give_negative_leverage() {
    // Cada caída de 4 % va seguida de un movimiento de 4 %, y cada subida, de uno de 1 %.
    double[] block = {-0.04, 0.04, 0.01, 0.01};
    double[] returns = new double[20];
    for (int i = 0; i < returns.length; i++) {
      returns[i] = block[i % block.length];
    }

    LeverageEffect leverage = of(ReturnMemoryTest.fromReturns(returns));

    assertThat(leverage.correlations().getFirst()).isNegative();
  }

  @Test
  void needs_lag_plus_five_returns() {
    // CA-9 retardo a retardo: con n = 14, k = 9 deja 5 pares y k = 10 solo 4.
    LeverageEffect leverage = of(TestCandles.simulated(1, 15).getFirst());

    assertThat(leverage.correlations().get(8)).as("k = 9").isFinite();
    assertThat(leverage.correlations().get(9)).as("k = 10").isNaN();
  }

  @Test
  void no_returns_leave_every_lag_undefined() {
    assertThat(of(TestCandles.closingAt(100)).correlations())
        .hasSize(10)
        .allMatch(value -> value.isNaN());
  }

  @Test
  void mean_of_paths() {
    ReturnSeries first = ReturnSeries.of(TWO_PATHS.get(0));
    ReturnSeries second = ReturnSeries.of(TWO_PATHS.get(1));
    List<Double> one = LeverageEffect.of(List.of(first)).correlations();
    List<Double> two = LeverageEffect.of(List.of(second)).correlations();

    List<Double> mean = LeverageEffect.of(List.of(first, second)).correlations();

    IntStream.range(0, 10)
        .forEach(lag ->
            assertThat(mean.get(lag))
                .as("k = %d", lag + 1)
                .isEqualTo((one.get(lag) + two.get(lag)) / 2));
  }

  @Test
  void undefined_lag_in_one_path_makes_the_mean_undefined() {
    ReturnSeries flat = ReturnSeries.of(TestCandles.flat(60, 100));
    ReturnSeries simulated = ReturnSeries.of(TWO_PATHS.getFirst());

    assertThat(LeverageEffect.of(List.of(simulated, flat)).correlations())
        .allMatch(value -> value.isNaN());
  }

  @Test
  void is_a_fact_section() {
    assertThat(of(TWO_PATHS.getFirst())).isInstanceOf(FactSection.class);
  }

  @Test
  void is_deterministic() {
    List<ReturnSeries> paths = TWO_PATHS.stream().map(ReturnSeries::of).toList();

    assertThat(LeverageEffect.of(paths)).isEqualTo(LeverageEffect.of(paths));
  }
}
