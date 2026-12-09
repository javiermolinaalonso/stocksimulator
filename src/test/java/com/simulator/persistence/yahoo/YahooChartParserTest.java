package com.simulator.persistence.yahoo;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.support.TestMarketData;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class YahooChartParserTest {

  private static final String NZ_SYMBOL = "FPH.NZ";

  private final YahooChartParser parser = new YahooChartParser();

  @Test
  void parses_a_recorded_response() {
    MarketHistory history = parser.parse("AAPL", fixture("chart-aapl.json"));

    assertThat(history)
        .isEqualTo(new MarketHistory("AAPL", "Apple Inc.", "USD", TestMarketData.AAPL_SESSIONS));
  }

  // 2025-01-05T21:00:00Z es ya 2025-01-06 en Auckland (UTC+13): la fecha de la sesión es la local
  // del mercado, no la de UTC.
  @Test
  void converts_timestamps_to_the_exchange_time_zone() {
    MarketHistory history = parser.parse(NZ_SYMBOL, fixture("chart-nz.json"));

    assertThat(history.currency()).isEqualTo("NZD");
    assertThat(history.sessions())
        .containsExactly(
            TestMarketData.session(
                LocalDate.of(2025, 1, 6), 35.0, 36.0, 34.5, 35.5, 35.5, 120_000L));
  }

  @ParameterizedTest
  @MethodSource("namedMetas")
  void prefers_long_name_then_short_name_then_symbol(String meta, String expectedName) {
    MarketHistory history = parser.parse(NZ_SYMBOL, oneSessionChart(meta));

    assertThat(history.name()).isEqualTo(expectedName);
  }

  static Stream<Arguments> namedMetas() {
    return Stream.of(
        Arguments.of(
            """
            {"currency":"NZD","symbol":"FPH.NZ","exchangeTimezoneName":"Pacific/Auckland",\
            "longName":"Apple Inc.","shortName":"Apple"}\
            """,
            "Apple Inc."),
        Arguments.of(
            """
            {"currency":"NZD","symbol":"FPH.NZ","exchangeTimezoneName":"Pacific/Auckland",\
            "shortName":"FISHER & PAYKEL"}\
            """,
            "FISHER & PAYKEL"),
        Arguments.of(
            """
            {"currency":"NZD","symbol":"FPH.NZ","exchangeTimezoneName":"Pacific/Auckland"}\
            """,
            NZ_SYMBOL));
  }

  @Test
  void parses_a_response_without_sessions() {
    MarketHistory history = parser.parse("AAPL", fixture("chart-empty.json"));

    assertThat(history.sessions()).isEmpty();
    assertThat(history.name()).isEqualTo("Apple Inc.");
  }

  @Test
  void missing_positions_are_null() {
    String body =
        """
        {"chart":{"result":[{"meta":{"currency":"NZD","symbol":"FPH.NZ",\
        "exchangeTimezoneName":"Pacific/Auckland"},"timestamp":[1736110800,1736197200],\
        "indicators":{"quote":[{"open":[35.0,35.5],"high":[36.0,36.5],"low":[34.5,35.0],\
        "close":[35.5],"volume":[120000,90000]}],"adjclose":[{"adjclose":[35.5,36.0]}]}}],\
        "error":null}}\
        """;

    MarketHistory history = parser.parse(NZ_SYMBOL, body);

    assertThat(history.sessions()).extracting(MarketSession::close).containsExactly(35.5, null);
  }

  @Test
  void missing_currency_is_null() {
    String meta =
        """
        {"symbol":"FPH.NZ","exchangeTimezoneName":"Pacific/Auckland","longName":"Fisher"}\
        """;

    MarketHistory history = parser.parse(NZ_SYMBOL, oneSessionChart(meta));

    assertThat(history.currency()).isNull();
  }

  @Test
  void detects_an_unknown_ticker() {
    assertThatThrownBy(() -> parser.parse("ZZZZ", fixture("chart-not-found.json")))
        .isInstanceOfSatisfying(
            UnknownTickerException.class, error -> assertThat(error.symbol()).isEqualTo("ZZZZ"));
  }

  @ParameterizedTest
  @MethodSource("unexpectedResponses")
  void rejects_unexpected_responses(String body) {
    assertThatThrownBy(() -> parser.parse("AAPL", body))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  static Stream<String> unexpectedResponses() {
    return Stream.of(
        "no es json",
        "{}",
        """
        {"chart":{"result":[],"error":null}}\
        """,
        """
        {"chart":{"result":null,"error":{"code":"Internal Server Error"}}}\
        """,
        oneSessionChart(
            """
            {"currency":"USD","symbol":"AAPL","longName":"Apple Inc."}\
            """),
        oneSessionChart(
            """
            {"currency":"USD","symbol":"AAPL","exchangeTimezoneName":"Mars/Olympus"}\
            """));
  }

  private static String oneSessionChart(String meta) {
    return """
    {"chart":{"result":[{"meta":%s,"timestamp":[1736110800],"indicators":{"quote":[{\
    "open":[35.0],"high":[36.0],"low":[34.5],"close":[35.5],"volume":[120000]}],\
    "adjclose":[{"adjclose":[35.5]}]}}],"error":null}}\
    """
        .formatted(meta);
  }

  private static String fixture(String name) {
    try (InputStream input = YahooChartParserTest.class.getResourceAsStream("/yahoo/" + name)) {
      return new String(input.readAllBytes(), UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
