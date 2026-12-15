package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OptionQuoteTest {

  private static final OptionValuation VALUATION = new OptionValuation(10, 0.5, 0.02, -0.05, 0.2);

  private static OptionQuote quote(double bid, double mid, double ask) {
    return new OptionQuote(bid, mid, ask, 0.3, VALUATION, 10, 20);
  }

  @Test
  void builds_a_valid_quote() {
    OptionQuote quote = quote(9.9, 10, 10.1);

    assertThat(quote.bid()).isEqualTo(9.9);
    assertThat(quote.mid()).isEqualTo(10);
    assertThat(quote.ask()).isEqualTo(10.1);
    assertThat(quote.impliedVolatility()).isEqualTo(0.3);
    assertThat(quote.valuation()).isEqualTo(VALUATION);
    assertThat(quote.volume()).isEqualTo(10);
    assertThat(quote.openInterest()).isEqualTo(20);
  }

  @ParameterizedTest
  @CsvSource({
    "-0.1, 10, 10.1",
    "10.5, 10, 11",
    "9.9, 10, 9.95",
    "NaN, 10, 10.1",
    "9.9, NaN, 10.1",
    "9.9, 10, NaN",
    "9.9, 10, Infinity",
    "-Infinity, 10, 10.1"
  })
  void rejects_inconsistent_prices(double bid, double mid, double ask) {
    assertThatThrownBy(() -> quote(bid, mid, ask)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void accepts_a_zero_quote() {
    OptionQuote quote = quote(0, 0, 0.005);

    assertThat(quote.mid()).isZero();
  }

  @Test
  void rejects_negative_activity() {
    assertThatThrownBy(() -> new OptionQuote(9.9, 10, 10.1, 0.3, VALUATION, -1, 20))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new OptionQuote(9.9, 10, 10.1, 0.3, VALUATION, 10, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_volatility(double iv) {
    assertThatThrownBy(() -> new OptionQuote(9.9, 10, 10.1, iv, VALUATION, 10, 20))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_valuation() {
    assertThatThrownBy(() -> new OptionQuote(9.9, 10, 10.1, 0.3, null, 10, 20))
        .isInstanceOf(NullPointerException.class);
  }
}
