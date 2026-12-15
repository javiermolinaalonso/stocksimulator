package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.statistics.RealizedStatistics;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CandleVolatilityTest {

  private static final double SQRT_252 = Math.sqrt(252.0);
  private static final int HISTORY = 252;

  private static List<Candle> enginePath(PriceModelSettings model, int days) {
    return TestSimulations.engine()
        .simulatePath(TestSimulations.config(1, days, model), 0)
        .candles();
  }

  private static Candle scaled(Candle candle, double factor) {
    return new Candle(
        candle.date(),
        candle.open() * factor,
        candle.high() * factor,
        candle.low() * factor,
        candle.close() * factor,
        candle.volume());
  }

  @Test
  void exposes_the_one_year_history_and_riskmetrics_decay() {
    assertThat(CandleVolatility.HISTORY_SESSIONS).isEqualTo(252);
    assertThat(CandleVolatility.EWMA_DECAY).isEqualTo(0.94);
  }

  @ParameterizedTest
  @ValueSource(ints = {252, 300})
  void constant_magnitude_series_recovers_sigma(int session) {
    List<Candle> candles = TestOptionSeries.constantMagnitude(0.30, 300, 42L);

    CandleVolatility volatility = CandleVolatility.at(candles, session);

    assertThat(volatility.shortTermVolatility()).isCloseTo(0.30, within(0.30 * 1e-12));
    assertThat(volatility.longRunVolatility()).isCloseTo(0.30, within(0.30 * 0.01));
    assertThat(volatility.semideviationRatio()).isCloseTo(1.0, within(1e-12));
  }

  @Test
  void ewma_weights_the_last_return_by_one_minus_lambda() {
    double a = 0.01;
    double b = 0.05;
    double[] returns = new double[252];
    for (int i = 0; i < 251; i++) {
      returns[i] = i % 2 == 0 ? a : -a;
    }
    returns[251] = b;
    double lambda = 0.94;
    double lambda251 = Math.pow(lambda, 251);
    double meanSquare = (251 * a * a + b * b) / 252;
    double expectedVariance =
        lambda * (lambda251 * meanSquare + (1 - lambda251) * a * a) + (1 - lambda) * b * b;
    double expected = Math.sqrt(252 * expectedVariance);

    CandleVolatility volatility =
        CandleVolatility.at(TestOptionSeries.fromLogReturns(returns), 252);

    assertThat(volatility.shortTermVolatility()).isCloseTo(expected, within(expected * 1e-12));
  }

  @Test
  void long_run_is_the_realized_volatility_of_the_window() {
    List<Candle> candles = enginePath(TestSimulations.gbm(0.08, 0.30), 400);

    CandleVolatility volatility = CandleVolatility.at(candles, 350);

    assertThat(volatility.longRunVolatility())
        .isEqualTo(RealizedStatistics.annualizedVolatility(candles.subList(98, 351)).getAsDouble());
  }

  @Test
  void ignores_candles_after_the_session() {
    List<Candle> candles = enginePath(TestSimulations.gbm(0.08, 0.30), 400);
    List<Candle> changed = new ArrayList<>(candles.subList(0, 301));
    for (int i = 301; i < candles.size(); i++) {
      changed.add(scaled(candles.get(i), 2.0));
    }

    CandleVolatility expected = CandleVolatility.at(candles, 300);

    assertThat(CandleVolatility.at(changed, 300)).isEqualTo(expected);
    assertThat(CandleVolatility.at(candles.subList(0, 301), 300)).isEqualTo(expected);
  }

  @Test
  void ignores_candles_before_the_window() {
    List<Candle> candles = enginePath(TestSimulations.gbm(0.08, 0.30), 400);
    List<Candle> changed = new ArrayList<>();
    for (int i = 0; i < candles.size(); i++) {
      changed.add(i < 300 - HISTORY ? scaled(candles.get(i), 3.0) : candles.get(i));
    }

    assertThat(CandleVolatility.at(changed, 300)).isEqualTo(CandleVolatility.at(candles, 300));
  }

  @Test
  void recent_turbulence_lifts_short_term_above_long_run() {
    List<Candle> candles = TestOptionSeries.regimeShift(0.15, 280, 0.60, 20);

    CandleVolatility volatility = CandleVolatility.at(candles, candles.size() - 1);

    assertThat(volatility.shortTermVolatility()).isGreaterThan(volatility.longRunVolatility());
    assertThat(volatility.shortTermVolatility()).isCloseTo(0.51, within(0.03));
    assertThat(volatility.longRunVolatility()).isCloseTo(0.22, within(0.03));
  }

  @Test
  void recent_calm_lowers_short_term_below_long_run() {
    List<Candle> candles = TestOptionSeries.regimeShift(0.60, 280, 0.15, 20);

    CandleVolatility volatility = CandleVolatility.at(candles, candles.size() - 1);

    assertThat(volatility.shortTermVolatility()).isLessThan(volatility.longRunVolatility());
    assertThat(volatility.shortTermVolatility()).isCloseTo(0.35, within(0.03));
    assertThat(volatility.longRunVolatility()).isCloseTo(0.58, within(0.03));
  }

  @Test
  void falls_stronger_than_rises_give_a_ratio_above_one() {
    CandleVolatility volatility =
        CandleVolatility.at(TestOptionSeries.asymmetric(0.010, 0.0115, 300), 300);

    assertThat(volatility.semideviationRatio()).isCloseTo(1.15, within(1e-12));
    assertThat(volatility.upsideSemideviation()).isCloseTo(0.010 * SQRT_252, within(1e-12));
    assertThat(volatility.downsideSemideviation()).isCloseTo(0.0115 * SQRT_252, within(1e-12));
  }

  @Test
  void symmetric_moves_give_a_ratio_of_one() {
    CandleVolatility volatility =
        CandleVolatility.at(TestOptionSeries.asymmetric(0.01, 0.01, 300), 300);

    assertThat(volatility.semideviationRatio()).isCloseTo(1.0, within(1e-12));
  }

  @Test
  void only_rises_give_no_downside_and_a_zero_ratio() {
    double[] returns = new double[300];
    Arrays.fill(returns, 0.01);

    CandleVolatility volatility =
        CandleVolatility.at(TestOptionSeries.fromLogReturns(returns), 300);

    assertThat(volatility.downsideSemideviation()).isZero();
    assertThat(volatility.upsideSemideviation()).isCloseTo(0.01 * SQRT_252, within(1e-12));
    assertThat(volatility.semideviationRatio()).isZero();
  }

  @Test
  void only_falls_give_no_upside_and_an_infinite_ratio() {
    double[] returns = new double[300];
    Arrays.fill(returns, -0.01);

    CandleVolatility volatility =
        CandleVolatility.at(TestOptionSeries.fromLogReturns(returns), 300);

    assertThat(volatility.upsideSemideviation()).isZero();
    assertThat(volatility.downsideSemideviation()).isCloseTo(0.01 * SQRT_252, within(1e-12));
    assertThat(volatility.semideviationRatio()).isEqualTo(Double.POSITIVE_INFINITY);
  }

  @Test
  void constant_price_gives_zero_volatility_and_a_neutral_ratio() {
    CandleVolatility volatility =
        CandleVolatility.at(TestOptionSeries.fromLogReturns(new double[300]), 300);

    assertThat(volatility.shortTermVolatility()).isZero();
    assertThat(volatility.longRunVolatility()).isZero();
    assertThat(volatility.downsideSemideviation()).isZero();
    assertThat(volatility.upsideSemideviation()).isZero();
    assertThat(volatility.semideviationRatio()).isEqualTo(1.0);
  }

  @Test
  void estimates_are_finite_and_non_negative() {
    List<PriceModelSettings> models =
        List.of(TestSimulations.gbm(0.08, 0.30), TestSimulations.gjr(Map.of()));
    for (PriceModelSettings model : models) {
      List<Candle> candles = enginePath(model, 600);
      for (int session = HISTORY; session < candles.size(); session += 7) {
        CandleVolatility volatility = CandleVolatility.at(candles, session);

        assertThat(volatility.shortTermVolatility()).isFinite().isNotNegative();
        assertThat(volatility.longRunVolatility()).isFinite().isNotNegative();
        assertThat(volatility.downsideSemideviation()).isFinite().isNotNegative();
        assertThat(volatility.upsideSemideviation()).isFinite().isNotNegative();
        assertThat(volatility.semideviationRatio()).isFinite().isPositive();
      }
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 0, 251, 301})
  void rejects_a_session_without_enough_history(int session) {
    List<Candle> candles = TestOptionSeries.constantMagnitude(0.30, 300, 42L);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> CandleVolatility.at(candles, session))
        .withMessageContaining("252");
  }

  @Test
  void rejects_a_null_candle_list() {
    assertThatNullPointerException().isThrownBy(() -> CandleVolatility.at(null, 252));
  }
}
