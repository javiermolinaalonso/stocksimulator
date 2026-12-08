package com.simulator.domain.market;

import static com.simulator.support.TestMarketData.FROM;
import static com.simulator.support.TestMarketData.session;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MarketSessionTest {

  @Test
  void requires_a_date() {
    assertThatThrownBy(() -> session(null, 10.0, 11.0, 9.0, 10.5, 10.5, 100L))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void accepts_missing_values() {
    MarketSession empty = session(FROM, null, null, null, null, null, null);

    assertThat(empty.date()).isEqualTo(FROM);
    assertThat(empty.open()).isNull();
    assertThat(empty.high()).isNull();
    assertThat(empty.low()).isNull();
    assertThat(empty.close()).isNull();
    assertThat(empty.adjustedClose()).isNull();
    assertThat(empty.volume()).isNull();
  }
}
