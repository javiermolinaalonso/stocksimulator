package com.simulator.domain.rates;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RateQuoteTest {

  @Test
  void rejects_null_date() {
    assertThatThrownBy(() -> new RateQuote(null, 42.72)).isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_non_finite_quote(double quote) {
    assertThatThrownBy(() -> new RateQuote(LocalDate.of(2026, 12, 15), quote))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
