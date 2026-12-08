package com.simulator.domain.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class MarketDataExceptionsTest {

  @Test
  void unknown_ticker_exposes_the_symbol() {
    UnknownTickerException error = new UnknownTickerException("ZZZZ");

    assertThat(error.symbol()).isEqualTo("ZZZZ");
    assertThat(error.getMessage()).contains("ZZZZ");
  }

  @Test
  void unavailable_keeps_reason_and_cause() {
    IOException cause = new IOException("connection reset");

    MarketDataUnavailableException error = new MarketDataUnavailableException("HTTP 503", cause);

    assertThat(error.getMessage()).isEqualTo("HTTP 503");
    assertThat(error.getCause()).isSameAs(cause);
  }

  // Si fueran IllegalArgumentException, GlobalExceptionHandler.handleIllegalArgument las
  // capturaría con un título que no les corresponde.
  @Test
  void market_errors_are_not_illegal_arguments() {
    assertThat(new UnknownTickerException("ZZZZ"))
        .isInstanceOf(RuntimeException.class)
        .isNotInstanceOf(IllegalArgumentException.class);
    assertThat(new MarketDataUnavailableException("HTTP 503", new IOException("boom")))
        .isInstanceOf(RuntimeException.class)
        .isNotInstanceOf(IllegalArgumentException.class);
  }
}
