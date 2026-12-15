package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BidAskTest {

  @ParameterizedTest
  @CsvSource({"0, 0", "0, 0.01", "1.2, 1.3"})
  void accepts_a_valid_spread(double bid, double ask) {
    BidAsk quote = new BidAsk(bid, ask);

    assertThat(quote.bid()).isEqualTo(bid);
    assertThat(quote.ask()).isEqualTo(ask);
  }

  @ParameterizedTest
  @CsvSource({"-0.01, 1", "1.3, 1.2", "NaN, 1", "0, NaN", "0, Infinity", "Infinity, Infinity"})
  void rejects_an_invalid_spread(double bid, double ask) {
    assertThatThrownBy(() -> new BidAsk(bid, ask)).isInstanceOf(IllegalArgumentException.class);
  }
}
