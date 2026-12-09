package com.simulator.persistence.twelvedata;

import static com.simulator.support.TestMarketData.recordedResponse;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.simulator.domain.market.MarketDataNotConfiguredException;
import com.simulator.domain.market.MarketDataRateLimitedException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.market.TickerNotInPlanException;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.support.TestMarketData;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

// Ningún test sale a internet ni ve una clave real (ADR 0006): un HttpServer del JDK en loopback
// sirve las respuestas grabadas de src/test/resources/twelvedata/ con una clave ficticia.
class TwelveDataMarketDataSourceTest {

  private static final String API_KEY = "test-key-123";
  private static final Duration TIMEOUT = Duration.ofSeconds(2);
  private static final LocalDate TWENTY_YEARS_FROM = LocalDate.of(2006, 12, 7);
  private static final LocalDate TWENTY_YEARS_TO = LocalDate.of(2026, 12, 7);
  private static final String AAPL_BODY = recordedResponse("time-series-aapl.json");
  private static final String NO_DATA_BODY = recordedResponse("time-series-no-data.json");
  private static final String RATE_LIMIT_BODY = recordedResponse("time-series-rate-limit.json");
  private static final String UNAUTHORIZED_BODY =
      """
      {"code":401,"message":"**apikey** parameter is incorrect or not specified.",\
      "status":"error"}\
      """;

  private record RecordedRequest(String method, String rawPath, String rawQuery) {

    Map<String, String> query() {
      return Arrays.stream(rawQuery.split("&"))
          .map(pair -> pair.split("=", 2))
          .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], UTF_8)));
    }

    String startDate() {
      return query().get("start_date");
    }
  }

  private record Reply(int status, String body) {}

  private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
  private HttpServer server;
  private URI baseUri;
  private boolean stopped;
  private volatile Function<RecordedRequest, Reply> responder = request -> ok(AAPL_BODY);
  private TwelveDataMarketDataSource source;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", this::respond);
    server.start();
    baseUri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    source = new TwelveDataMarketDataSource(baseUri, API_KEY, TIMEOUT);
  }

  @AfterEach
  void stopServer() {
    if (!stopped) {
      server.stop(0);
    }
  }

  private void respond(HttpExchange exchange) throws IOException {
    RecordedRequest request =
        new RecordedRequest(
            exchange.getRequestMethod(),
            exchange.getRequestURI().getRawPath(),
            exchange.getRequestURI().getRawQuery());
    requests.add(request);
    Reply reply = responder.apply(request);
    byte[] bytes = reply.body().getBytes(UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(reply.status(), bytes.length);
    try (OutputStream output = exchange.getResponseBody()) {
      output.write(bytes);
    }
  }

  // CA-1 y CA-2: una sola petición con las velas ya ajustadas; end_date lleva un día de margen.
  @Test
  void requests_the_adjusted_daily_series_of_the_period() {
    MarketHistory history = source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO);

    assertThat(requests).hasSize(1);
    RecordedRequest request = requests.getFirst();
    assertThat(request.method()).isEqualTo("GET");
    assertThat(request.rawPath()).isEqualTo("/time_series");
    assertThat(request.query())
        .isEqualTo(
            Map.of(
                "symbol", "AAPL",
                "interval", "1day",
                "start_date", "2025-01-02",
                "end_date", "2025-01-09",
                "order", "ASC",
                "adjust", "all",
                "outputsize", "5000",
                "apikey", API_KEY));
    assertThat(history)
        .isEqualTo(new MarketHistory("AAPL", "AAPL", "USD", TestMarketData.AAPL_ADJUSTED_SESSIONS));
  }

  @Test
  void encodes_the_symbol() {
    source.fetchDaily("^GSPC", TestMarketData.FROM, TestMarketData.TO);

    assertThat(requests.getFirst().rawQuery()).contains("symbol=%5EGSPC");
  }

  // CA-10: 7306 días naturales son dos ventanas de 5000 días como máximo, pedidas en orden.
  @Test
  void splits_twenty_years_into_two_windows() {
    responder = request -> ok(oneSessionOn(request.startDate()));

    MarketHistory history = source.fetchDaily("AAPL", TWENTY_YEARS_FROM, TWENTY_YEARS_TO);

    assertThat(requests)
        .extracting(TwelveDataMarketDataSourceTest::windowOf)
        .containsExactly(List.of("2006-12-07", "2020-08-15"), List.of("2020-08-15", "2026-12-08"));
    assertThat(history.sessions())
        .extracting(MarketSession::date)
        .containsExactly(LocalDate.of(2006, 12, 7), LocalDate.of(2020, 8, 15));
  }

  @ParameterizedTest(name = "{0}..{1}")
  @MethodSource("windowBoundaries")
  void window_boundaries(LocalDate from, LocalDate to, List<List<String>> expectedWindows) {
    responder = request -> ok(oneSessionOn(request.startDate()));

    source.fetchDaily("AAPL", from, to);

    assertThat(requests)
        .extracting(TwelveDataMarketDataSourceTest::windowOf)
        .containsExactlyElementsOf(expectedWindows);
  }

  static Stream<Arguments> windowBoundaries() {
    return Stream.of(
        Arguments.of(
            LocalDate.of(2010, 1, 1),
            LocalDate.of(2023, 9, 9),
            List.of(List.of("2010-01-01", "2023-09-10"))),
        Arguments.of(
            LocalDate.of(2010, 1, 1),
            LocalDate.of(2023, 9, 10),
            List.of(List.of("2010-01-01", "2023-09-10"), List.of("2023-09-10", "2023-09-11"))));
  }

  // Un periodo anterior a la salida a bolsa: la ventana sin datos no tumba la importación.
  @Test
  void a_window_without_data_adds_no_sessions() {
    responder =
        request ->
            request.startDate().equals("2006-12-07") ? new Reply(400, NO_DATA_BODY) : ok(AAPL_BODY);

    MarketHistory history = source.fetchDaily("AAPL", TWENTY_YEARS_FROM, TWENTY_YEARS_TO);

    assertThat(requests).hasSize(2);
    assertThat(history.currency()).isEqualTo("USD");
    assertThat(history.sessions()).isEqualTo(TestMarketData.AAPL_ADJUSTED_SESSIONS);
  }

  @Test
  void an_error_in_any_window_fails_the_whole_import() {
    responder =
        request ->
            request.startDate().equals("2006-12-07")
                ? ok(AAPL_BODY)
                : new Reply(429, RATE_LIMIT_BODY);

    assertThatThrownBy(() -> source.fetchDaily("AAPL", TWENTY_YEARS_FROM, TWENTY_YEARS_TO))
        .isInstanceOf(MarketDataRateLimitedException.class);
    assertThat(requests).hasSize(2);
  }

  // CA-7, CA-8, CA-9 y CA-11: el cuerpo manda aunque el estado HTTP sea 200.
  @ParameterizedTest(name = "HTTP {0} -> {2}")
  @MethodSource("errors")
  void maps_errors(int status, String body, Class<?> expected) {
    responder = request -> new Reply(status, body);

    assertThatThrownBy(() -> source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOf(expected);
  }

  static Stream<Arguments> errors() {
    String notFound = recordedResponse("time-series-not-found.json");
    String notInPlan = recordedResponse("time-series-not-in-plan.json");
    return Stream.of(
        Arguments.of(200, notFound, UnknownTickerException.class),
        Arguments.of(404, notFound, UnknownTickerException.class),
        Arguments.of(200, notInPlan, TickerNotInPlanException.class),
        Arguments.of(404, notInPlan, TickerNotInPlanException.class),
        Arguments.of(200, RATE_LIMIT_BODY, MarketDataRateLimitedException.class),
        Arguments.of(429, RATE_LIMIT_BODY, MarketDataRateLimitedException.class),
        Arguments.of(401, UNAUTHORIZED_BODY, MarketDataUnavailableException.class),
        Arguments.of(
            500, "<html>Internal Server Error</html>", MarketDataUnavailableException.class),
        Arguments.of(200, "{", MarketDataUnavailableException.class));
  }

  @Test
  void maps_connection_failures_to_unavailable() {
    stopServerNow();

    assertThatThrownBy(() -> source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  // CA-6: sin clave no se gasta cuota ni se llama a nadie.
  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void missing_api_key_fails_before_any_request(String apiKey) {
    TwelveDataMarketDataSource withoutKey =
        new TwelveDataMarketDataSource(baseUri, apiKey, TIMEOUT);

    assertThatThrownBy(() -> withoutKey.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOf(MarketDataNotConfiguredException.class);
    assertThat(requests).isEmpty();
  }

  enum Failure {
    UNAUTHORIZED,
    SERVER_ERROR,
    CONNECTION_DOWN
  }

  // Los cuerpos repiten la query recibida, con la clave, como haría un proxy o un error verboso:
  // ni el motivo de la excepción ni el de sus causas puede copiar el cuerpo, la query o la URI.
  @ParameterizedTest
  @EnumSource(Failure.class)
  void errors_never_reveal_the_api_key(Failure failure) {
    switch (failure) {
      case UNAUTHORIZED ->
          responder =
              request ->
                  new Reply(
                      401,
                      "{\"code\":401,\"message\":\"**apikey** "
                          + request.rawQuery()
                          + " is incorrect.\",\"status\":\"error\"}");
      case SERVER_ERROR ->
          responder = request -> new Reply(500, "<html>" + request.rawQuery() + "</html>");
      case CONNECTION_DOWN -> stopServerNow();
    }

    Throwable error =
        catchThrowable(() -> source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO));

    assertThat(error).isInstanceOf(MarketDataUnavailableException.class);
    for (Throwable cause = error; cause != null; cause = cause.getCause()) {
      assertThat(String.valueOf(cause.getMessage())).doesNotContain(API_KEY);
      assertThat(cause.toString()).doesNotContain(API_KEY);
    }
  }

  private void stopServerNow() {
    server.stop(0);
    stopped = true;
  }

  private static List<String> windowOf(RecordedRequest request) {
    Map<String, String> query = request.query();
    return List.of(query.get("start_date"), query.get("end_date"));
  }

  private static Reply ok(String body) {
    return new Reply(200, body);
  }

  private static String oneSessionOn(String date) {
    return """
    {"meta":{"symbol":"AAPL","interval":"1day","currency":"USD"},"values":[\
    {"datetime":"%s","open":"100.0","high":"110.0","low":"95.0","close":"105.0",\
    "volume":"1000"}],"status":"ok"}\
    """
        .formatted(date);
  }
}
