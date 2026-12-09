package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.Assertions.withinPercentage;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import com.simulator.support.TestMarketData;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RealizedStatisticsTest {

  // Los resultados son fracciones de orden 1 obtenidas con pow/log/sqrt sobre unos cientos de
  // cierres; el error de redondeo acumulado queda varios órdenes por debajo de 1e-12.
  private static final Offset<Double> TOLERANCE = within(1e-12);

  private static List<Candle> closes(double... closes) {
    double[][] openClose = new double[closes.length][];
    for (int i = 0; i < closes.length; i++) {
      openClose[i] = new double[] {closes[i], closes[i]};
    }
    return TestCandles.of(openClose);
  }

  // c_i = 100 · 1.18^(i/252): crecimiento compuesto constante, un año bursátil con 253 cierres.
  private static List<Candle> constantGrowthYear() {
    double[] values = new double[253];
    for (int i = 0; i < values.length; i++) {
      values[i] = 100.0 * Math.pow(1.18, i / 252.0);
    }
    return closes(values);
  }

  private static List<Candle> linear(int count, double first, double last) {
    double[] values = new double[count];
    for (int i = 0; i < count; i++) {
      values[i] = first + (last - first) * i / (count - 1);
    }
    return closes(values);
  }

  @Test
  void annualized_return_over_one_trading_year_is_the_total_return() {
    // n − 1 = 252, el exponente 252/(n − 1) vale 1 y queda c_n / c_1 − 1 = 0,18.
    assertThat(RealizedStatistics.annualizedReturn(constantGrowthYear()))
        .hasValueCloseTo(0.18, TOLERANCE);
  }

  @Test
  void annualized_return_compounds_a_half_year() {
    // 127 cierres → n − 1 = 126, exponente 2: 1,1² − 1 = 0,21. Los intermedios no cuentan.
    assertThat(RealizedStatistics.annualizedReturn(linear(127, 100.0, 110.0)))
        .hasValueCloseTo(0.21, TOLERANCE);
  }

  @Test
  void annualized_return_can_be_negative() {
    assertThat(RealizedStatistics.annualizedReturn(linear(253, 100.0, 80.0)))
        .hasValueCloseTo(-0.20, TOLERANCE);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1})
  void annualized_return_needs_two_sessions(int sessions) {
    assertThat(RealizedStatistics.annualizedReturn(TestCandles.flat(sessions, 100.0))).isEmpty();
  }

  @Test
  void annualized_return_is_empty_when_it_overflows() {
    // 2 sesiones → exponente 252: 20^252 ≈ 1e327 supera Double.MAX_VALUE (≈ 1,8e308).
    assertThat(RealizedStatistics.annualizedReturn(closes(1.0, 20.0))).isEmpty();
  }

  @Test
  void annualized_return_keeps_large_finite_values() {
    // 1,1^252 − 1 ≈ 2,6e10: grande pero finito. El exponente 252 amplifica el error relativo del
    // cociente hasta ~3e-14; con esta magnitud solo tiene sentido una tolerancia relativa (1e-11).
    assertThat(RealizedStatistics.annualizedReturn(closes(100.0, 110.0)))
        .hasValueCloseTo(Math.pow(1.1, 252) - 1.0, withinPercentage(1e-9));
  }

  @Test
  void volatility_of_alternating_log_returns() {
    // Rendimientos +0,01, −0,01, +0,01, −0,01: media 0, varianza muestral 4·0,0001/3.
    double up = 100.0 * Math.exp(0.01);
    List<Candle> candles = closes(100.0, up, 100.0, up, 100.0);

    assertThat(RealizedStatistics.annualizedVolatility(candles))
        .hasValueCloseTo(0.18330302779823363, TOLERANCE);
  }

  @Test
  void volatility_of_constant_growth_is_zero() {
    assertThat(RealizedStatistics.annualizedVolatility(constantGrowthYear()))
        .hasValueCloseTo(0.0, TOLERANCE);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2})
  void volatility_needs_three_sessions(int sessions) {
    // La desviación típica muestral necesita al menos dos rendimientos.
    assertThat(RealizedStatistics.annualizedVolatility(TestCandles.flat(sessions, 100.0)))
        .isEmpty();
  }

  @Test
  void uses_only_close_prices() {
    // AAPL_CANDLES tiene open ≠ close y mechas amplias; con open = high = low = close salen igual.
    List<Candle> withWicks = TestMarketData.AAPL_CANDLES;
    List<Candle> closesOnly = closes(withWicks.stream().mapToDouble(Candle::close).toArray());

    assertThat(RealizedStatistics.annualizedReturn(withWicks))
        .isEqualTo(RealizedStatistics.annualizedReturn(closesOnly));
    assertThat(RealizedStatistics.annualizedVolatility(withWicks))
        .isEqualTo(RealizedStatistics.annualizedVolatility(closesOnly));
  }

  @Test
  void matches_the_reference_fixture() {
    // Cierres [105, 102, 106, 110]: (110/105)^(252/3) − 1 y la desviación muestral de
    // ln(102/105), ln(106/102), ln(110/106) por √252. #67 comprueba estos valores en la API.
    List<Candle> candles = TestMarketData.AAPL_CANDLES;

    assertThat(RealizedStatistics.annualizedReturn(candles))
        .hasValueCloseTo(
            TestMarketData.AAPL_ANNUALIZED_RETURN, within(TestMarketData.RETURN_TOLERANCE));
    assertThat(RealizedStatistics.annualizedVolatility(candles))
        .hasValueCloseTo(
            TestMarketData.AAPL_ANNUALIZED_VOLATILITY, within(TestMarketData.VOLATILITY_TOLERANCE));
  }

  @Test
  void rejects_null_candles() {
    assertThatNullPointerException().isThrownBy(() -> RealizedStatistics.annualizedReturn(null));
    assertThatNullPointerException()
        .isThrownBy(() -> RealizedStatistics.annualizedVolatility(null));
  }
}
