package com.simulator.domain.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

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

  @Test
  void not_configured_keeps_its_reason() {
    assertThat(new MarketDataNotConfiguredException("missing api key"))
        .hasMessage("missing api key");
  }

  @Test
  void rate_limited_keeps_its_reason() {
    assertThat(new MarketDataRateLimitedException("code 429")).hasMessage("code 429");
  }

  @Test
  void not_in_plan_exposes_the_symbol() {
    TickerNotInPlanException error = new TickerNotInPlanException("SAN");

    assertThat(error.symbol()).isEqualTo("SAN");
    assertThat(error.getMessage()).contains("SAN");
  }

  static Stream<RuntimeException> newMarketErrors() {
    return Stream.of(
        new MarketDataNotConfiguredException("missing api key"),
        new MarketDataRateLimitedException("code 429"),
        new TickerNotInPlanException("SAN"));
  }

  // Cada una tiene su propio estado y mensaje en la API: ni handleIllegalArgument ni el handler de
  // «no disponible» deben capturarlas.
  @ParameterizedTest
  @MethodSource("newMarketErrors")
  void new_market_errors_are_neither_illegal_arguments_nor_unavailability(RuntimeException error) {
    assertThat(error)
        .isInstanceOf(RuntimeException.class)
        .isNotInstanceOf(IllegalArgumentException.class)
        .isNotInstanceOf(MarketDataUnavailableException.class);
  }
}
