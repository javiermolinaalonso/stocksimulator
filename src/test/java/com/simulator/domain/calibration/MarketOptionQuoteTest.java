package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.option.OptionType;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MarketOptionQuoteTest {

  private static final LocalDate EXPIRY = LocalDate.of(2026, 12, 18);

  @Test
  void mid_is_the_average_of_bid_and_ask() {
    var quote = new MarketOptionQuote(OptionType.PUT, 690, EXPIRY, 8.20, 8.42);

    assertThat(quote.mid()).isCloseTo(8.31, within(1e-12));
  }

  @ParameterizedTest
  @CsvSource({"0.0,1.5", "1.5,0.0", "0.0,0.0"})
  void zero_bid_or_ask_is_allowed(double bid, double ask) {
    assertThatCode(() -> new MarketOptionQuote(OptionType.CALL, 100, EXPIRY, bid, ask))
        .doesNotThrowAnyException();
  }

  @Test
  void crossed_quote_is_allowed() {
    assertThatCode(() -> new MarketOptionQuote(OptionType.CALL, 100, EXPIRY, 2.6, 2.5))
        .doesNotThrowAnyException();
  }

  @ParameterizedTest
  @CsvSource({
    "100.0,-0.01,1.0",
    "100.0,1.0,-0.01",
    "100.0,NaN,1.0",
    "100.0,1.0,NaN",
    "100.0,Infinity,1.0",
    "100.0,1.0,Infinity",
    "0.0,1.0,1.0",
    "-5.0,1.0,1.0",
    "NaN,1.0,1.0",
    "Infinity,1.0,1.0"
  })
  void rejects_invalid_prices(double strike, double bid, double ask) {
    assertThatThrownBy(() -> new MarketOptionQuote(OptionType.CALL, strike, EXPIRY, bid, ask))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_nulls() {
    assertThatThrownBy(() -> new MarketOptionQuote(null, 100, EXPIRY, 1, 2))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new MarketOptionQuote(OptionType.CALL, 100, null, 1, 2))
        .isInstanceOf(NullPointerException.class);
  }
}
