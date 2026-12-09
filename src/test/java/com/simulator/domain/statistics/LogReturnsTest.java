package com.simulator.domain.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import com.simulator.support.TestCandles;
import org.junit.jupiter.api.Test;

class LogReturnsTest {

  @Test
  void log_returns_close_to_close() {
    // Igualdad exacta: se calcula con ln(c_t / c_{t−1}), no con la resta de logaritmos.
    assertThat(LogReturns.of(TestCandles.closingAt(100.0, 110.0, 99.0)))
        .containsExactly(Math.log(110.0 / 100.0), Math.log(99.0 / 110.0));
  }

  @Test
  void flat_closes_have_zero_returns() {
    assertThat(LogReturns.of(TestCandles.flat(4, 50.0))).containsExactly(0.0, 0.0, 0.0);
  }

  @Test
  void single_candle_has_no_returns() {
    assertThat(LogReturns.of(TestCandles.closingAt(100.0))).isEmpty();
  }

  @Test
  void rejects_null() {
    assertThatNullPointerException().isThrownBy(() -> LogReturns.of(null));
  }
}
