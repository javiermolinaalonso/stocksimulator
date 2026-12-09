package com.simulator.persistence.twelvedata;

import static com.simulator.support.TestMarketData.recordedResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.market.AdjustedCandles;
import com.simulator.domain.market.MarketDataRateLimitedException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.market.TickerNotInPlanException;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.persistence.twelvedata.TwelveDataResponseParser.TimeSeriesPage;
import com.simulator.support.TestMarketData;
import java.time.LocalDate;
import java.util.function.Function;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class TwelveDataResponseParserTest {

  private static final String META =
      """
      "meta":{"symbol":"AAPL","interval":"1day","currency":"USD",\
      "exchange_timezone":"America/New_York","exchange":"NASDAQ","mic_code":"XNGS",\
      "type":"Common Stock"}\
      """;
  private static final String UNAUTHORIZED_BODY =
      """
      {"code":401,"message":"**apikey** parameter is incorrect or not specified.",\
      "status":"error"}\
      """;
  private static final String SERVER_ERROR_BODY =
      """
      {"code":500,"message":"boom","status":"error"}\
      """;

  private final TwelveDataResponseParser parser = new TwelveDataResponseParser();

  @Test
  void parses_a_recorded_response() {
    TimeSeriesPage page = parser.parse("AAPL", 200, recordedResponse("time-series-aapl.json"));

    assertThat(page.currency()).isEqualTo("USD");
    assertThat(page.sessions()).containsExactlyElementsOf(TestMarketData.AAPL_ADJUSTED_SESSIONS);
  }

  // CA-2: con adjust=all el factor close / close vale 1.0 exacto en IEEE 754, así que las velas
  // ajustadas coinciden bit a bit con las de referencia.
  @Test
  void adjusted_candles_of_a_recorded_response_are_the_reference_candles() {
    TimeSeriesPage page = parser.parse("AAPL", 200, recordedResponse("time-series-aapl.json"));

    assertThat(AdjustedCandles.of(page.sessions(), TestMarketData.FROM, TestMarketData.TO))
        .isEqualTo(TestMarketData.AAPL_CANDLES);
  }

  @Test
  void accepts_numbers_as_json_numbers_too() {
    String body =
        oneSession(
            """
            {"datetime":"2025-01-02","open":100.0,"high":"110.00000","low":"95.00000",\
            "close":"105.00000","volume":1000}\
            """);

    TimeSeriesPage page = parser.parse("AAPL", 200, body);

    assertThat(page.sessions())
        .containsExactly(
            TestMarketData.session(
                LocalDate.of(2025, 1, 2), 100.0, 110.0, 95.0, 105.0, 105.0, 1000L));
  }

  // CA-2: la sesión se conserva con el campo a null y AdjustedCandles la descarta después.
  @ParameterizedTest(name = "{0}")
  @MethodSource("incompleteSessions")
  void missing_or_unreadable_fields_are_null(
      String description, String session, Function<MarketSession, Object> field) {
    TimeSeriesPage page = parser.parse("AAPL", 200, oneSession(session));

    assertThat(page.sessions()).hasSize(1);
    assertThat(page.sessions().getFirst().date()).isEqualTo(LocalDate.of(2025, 1, 2));
    assertThat(field.apply(page.sessions().getFirst())).isNull();
  }

  static Stream<Arguments> incompleteSessions() {
    return Stream.of(
        incomplete(
            "missing volume",
            """
            "open":"100.0","high":"110.0","low":"95.0","close":"105.0"\
            """,
            MarketSession::volume),
        incomplete(
            "null close",
            """
            "open":"100.0","high":"110.0","low":"95.0","close":null,"volume":"1000"\
            """,
            MarketSession::close),
        incomplete(
            "empty high",
            """
            "open":"100.0","high":"","low":"95.0","close":"105.0","volume":"1000"\
            """,
            MarketSession::high),
        incomplete(
            "unreadable low",
            """
            "open":"100.0","high":"110.0","low":"n/a","close":"105.0","volume":"1000"\
            """,
            MarketSession::low),
        incomplete(
            "fractional volume",
            """
            "open":"100.0","high":"110.0","low":"95.0","close":"105.0","volume":"12.5"\
            """,
            MarketSession::volume));
  }

  private static Arguments incomplete(
      String description, String fields, Function<MarketSession, Object> field) {
    return Arguments.of(description, "{\"datetime\":\"2025-01-02\"," + fields + "}", field);
  }

  @Test
  void missing_currency_is_null() {
    String body =
        """
        {"meta":{"symbol":"AAPL","interval":"1day"},"values":[{"datetime":"2025-01-02",\
        "open":"100.0","high":"110.0","low":"95.0","close":"105.0","volume":"1000"}],\
        "status":"ok"}\
        """;

    TimeSeriesPage page = parser.parse("AAPL", 200, body);

    assertThat(page.currency()).isNull();
    assertThat(page.sessions()).hasSize(1);
  }

  @Test
  void parses_an_empty_series() {
    TimeSeriesPage page =
        parser.parse("AAPL", 200, "{" + META + ",\"values\":[],\"status\":\"ok\"}");

    assertThat(page.sessions()).isEmpty();
  }

  // El código lo da el cuerpo de error; el estado HTTP puede ser 200 o el mismo código.
  @ParameterizedTest(name = "{0} with HTTP {1}")
  @MethodSource("errorBodies")
  void maps_error_bodies(
      String description, int httpStatus, String body, String symbol, Class<?> expected) {
    ThrowingCallable parse = () -> parser.parse(symbol, httpStatus, body);

    assertThatThrownBy(parse).isInstanceOf(expected);
  }

  static Stream<Arguments> errorBodies() {
    return Stream.of(
            errorBody(
                "not-found",
                404,
                recordedResponse("time-series-not-found.json"),
                "ZZZZ",
                UnknownTickerException.class),
            errorBody(
                "not-in-plan",
                404,
                recordedResponse("time-series-not-in-plan.json"),
                "SAN",
                TickerNotInPlanException.class),
            errorBody(
                "rate-limit",
                429,
                recordedResponse("time-series-rate-limit.json"),
                "AAPL",
                MarketDataRateLimitedException.class),
            errorBody(
                "unauthorized",
                401,
                UNAUTHORIZED_BODY,
                "AAPL",
                MarketDataUnavailableException.class),
            errorBody(
                "server error",
                500,
                SERVER_ERROR_BODY,
                "AAPL",
                MarketDataUnavailableException.class))
        .flatMap(cases -> cases);
  }

  private static Stream<Arguments> errorBody(
      String description, int code, String body, String symbol, Class<?> expected) {
    return Stream.of(
        Arguments.of(description, 200, body, symbol, expected),
        Arguments.of(description, code, body, symbol, expected));
  }

  @Test
  void unknown_ticker_carries_the_symbol() {
    assertThatThrownBy(
            () -> parser.parse("ZZZZ", 404, recordedResponse("time-series-not-found.json")))
        .isInstanceOfSatisfying(
            UnknownTickerException.class, error -> assertThat(error.symbol()).isEqualTo("ZZZZ"));
  }

  @Test
  void ticker_not_in_plan_carries_the_symbol() {
    assertThatThrownBy(
            () -> parser.parse("SAN", 404, recordedResponse("time-series-not-in-plan.json")))
        .isInstanceOfSatisfying(
            TickerNotInPlanException.class, error -> assertThat(error.symbol()).isEqualTo("SAN"));
  }

  // ADR 0006: fuera del plan es un 404 cuyo mensaje contiene «available starting with», sin
  // distinguir mayúsculas; la palabra «plan» no es la señal.
  @ParameterizedTest(name = "{0} with HTTP {1}")
  @MethodSource("notInPlanBodies")
  void not_in_plan_is_detected_by_available_starting_with(
      String description, int httpStatus, String body) {
    assertThatThrownBy(() -> parser.parse("SAN", httpStatus, body))
        .isInstanceOfSatisfying(
            TickerNotInPlanException.class, error -> assertThat(error.symbol()).isEqualTo("SAN"));
  }

  static Stream<Arguments> notInPlanBodies() {
    return Stream.of(
            notInPlanBody("lower case", "available starting with"),
            notInPlanBody("mixed case", "Available Starting With"))
        .flatMap(cases -> cases);
  }

  private static Stream<Arguments> notInPlanBody(String description, String marker) {
    String body =
        "{\"code\":404,\"message\":\"This symbol is "
            + marker
            + " Grow. Consider upgrading your API Key now at https://twelvedata.com/pricing\","
            + "\"status\":\"error\"}";
    return Stream.of(Arguments.of(description, 200, body), Arguments.of(description, 404, body));
  }

  @Test
  void a_not_found_mentioning_plan_is_an_unknown_ticker() {
    String body =
        """
        {"code":404,"message":"**symbol** not found: ZZZZ. Check the explanation of the symbol \
        parameter.","status":"error"}\
        """;

    assertThatThrownBy(() -> parser.parse("ZZZZ", 404, body))
        .isInstanceOfSatisfying(
            UnknownTickerException.class, error -> assertThat(error.symbol()).isEqualTo("ZZZZ"));
  }

  // ADR 0006: sin cuerpo de error de Twelve Data, el código es el estado HTTP.
  @ParameterizedTest(name = "HTTP {0} with body \"{1}\"")
  @MethodSource("httpStatusWithoutErrorBody")
  void http_status_is_the_code_when_the_body_is_not_an_error(
      int httpStatus, String body, Class<?> expected) {
    assertThatThrownBy(() -> parser.parse("AAPL", httpStatus, body)).isInstanceOf(expected);
  }

  static Stream<Arguments> httpStatusWithoutErrorBody() {
    return Stream.of(
        Arguments.of(429, "", MarketDataRateLimitedException.class),
        Arguments.of(429, "<html>Too Many Requests</html>", MarketDataRateLimitedException.class),
        Arguments.of(404, "", UnknownTickerException.class),
        Arguments.of(500, "{}", MarketDataUnavailableException.class),
        Arguments.of(400, "", MarketDataUnavailableException.class));
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 400})
  void a_bad_request_other_than_no_data_is_unavailable(int httpStatus) {
    String body =
        """
        {"code":400,"message":"**start_date** parameter is invalid.","status":"error"}\
        """;

    assertThatThrownBy(() -> parser.parse("AAPL", httpStatus, body))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  // Comprobado con la clave real: un periodo sin datos llega con HTTP 400. Es una ventana vacía,
  // no un error, para que un periodo troceado anterior a la salida a bolsa no falle entero.
  @ParameterizedTest
  @ValueSource(ints = {200, 400})
  void no_data_is_an_empty_window(int httpStatus) {
    TimeSeriesPage page =
        parser.parse("AAPL", httpStatus, recordedResponse("time-series-no-data.json"));

    assertThat(page.sessions()).isEmpty();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unexpectedResponses")
  void rejects_unexpected_responses(String description, int httpStatus, String body) {
    assertThatThrownBy(() -> parser.parse("AAPL", httpStatus, body))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  static Stream<Arguments> unexpectedResponses() {
    return Stream.of(
        Arguments.of("not json", 200, "no es json"),
        Arguments.of("empty object", 200, "{}"),
        Arguments.of("ok without values", 200, "{\"status\":\"ok\"}"),
        Arguments.of(
            "values is not an array", 200, "{" + META + ",\"values\":{},\"status\":\"ok\"}"),
        Arguments.of(
            "session without datetime",
            200,
            oneSession(
                """
                {"open":"100.0","high":"110.0","low":"95.0","close":"105.0","volume":"1000"}\
                """)),
        Arguments.of(
            "invalid date",
            200,
            oneSession(
                """
                {"datetime":"2025-13-01","open":"100.0","high":"110.0","low":"95.0",\
                "close":"105.0","volume":"1000"}\
                """)),
        Arguments.of(
            "intraday datetime",
            200,
            oneSession(
                """
                {"datetime":"2025-01-02 15:30:00","open":"100.0","high":"110.0","low":"95.0",\
                "close":"105.0","volume":"1000"}\
                """)),
        Arguments.of("html server error", 500, "<html><body>Bad Gateway</body></html>"));
  }

  private static String oneSession(String session) {
    return "{" + META + ",\"values\":[" + session + "],\"status\":\"ok\"}";
  }
}
