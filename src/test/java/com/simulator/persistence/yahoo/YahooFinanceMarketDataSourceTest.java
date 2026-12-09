package com.simulator.persistence.yahoo;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.support.TestMarketData;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

// Ningún test sale a internet (ADR 0005): un HttpServer del JDK en loopback sirve las respuestas
// grabadas de src/test/resources/yahoo/.
class YahooFinanceMarketDataSourceTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(2);
  private static final String NOT_FOUND_BODY = fixture("chart-not-found.json");

  private record RecordedRequest(
      String method, String rawPath, String rawQuery, String userAgent) {}

  private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
  private HttpServer server;
  private boolean stopped;
  private volatile int status = 200;
  private volatile String body = fixture("chart-aapl.json");
  private YahooFinanceMarketDataSource source;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", this::respond);
    server.start();
    URI baseUri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    source = new YahooFinanceMarketDataSource(baseUri, TIMEOUT);
  }

  @AfterEach
  void stopServer() {
    if (!stopped) {
      server.stop(0);
    }
  }

  private void respond(HttpExchange exchange) throws IOException {
    requests.add(
        new RecordedRequest(
            exchange.getRequestMethod(),
            exchange.getRequestURI().getRawPath(),
            exchange.getRequestURI().getRawQuery(),
            exchange.getRequestHeaders().getFirst("User-Agent")));
    byte[] bytes = body.getBytes(UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream output = exchange.getResponseBody()) {
      output.write(bytes);
    }
  }

  @Test
  void requests_the_daily_chart_of_the_period() {
    MarketHistory history = source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO);

    assertThat(requests).hasSize(1);
    RecordedRequest request = requests.getFirst();
    assertThat(request.method()).isEqualTo("GET");
    assertThat(request.rawPath()).isEqualTo("/v8/finance/chart/AAPL");
    // period1 = from - 1 día (2025-01-01T00:00Z) y period2 = to + 2 días (2025-01-10T00:00Z).
    assertThat(queryOf(request))
        .isEqualTo(Map.of("period1", "1735689600", "period2", "1736467200", "interval", "1d"));
    assertThat(history).isEqualTo(TestMarketData.history("AAPL"));
  }

  @Test
  void sends_a_browser_user_agent() {
    source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO);

    assertThat(requests.getFirst().userAgent()).startsWith("Mozilla/5.0");
  }

  @Test
  void encodes_index_symbols_in_the_path() {
    source.fetchDaily("^GSPC", TestMarketData.FROM, TestMarketData.TO);

    assertThat(requests.getFirst().rawPath()).isEqualTo("/v8/finance/chart/%5EGSPC");
  }

  @Test
  void maps_yahoo_not_found_to_unknown_ticker() {
    status = 404;
    body = NOT_FOUND_BODY;

    assertThatThrownBy(() -> source.fetchDaily("ZZZZ", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOfSatisfying(
            UnknownTickerException.class, error -> assertThat(error.symbol()).isEqualTo("ZZZZ"));
  }

  // Solo un 404 se interpreta: cualquier otro estado es "no disponible" aunque el cuerpo diga
  // "Not Found", y un 404 que no viene de la API de gráficos tampoco es un ticker desconocido.
  @ParameterizedTest
  @MethodSource("rejections")
  void maps_rejections_and_server_errors_to_unavailable(int rejectedStatus, String rejectedBody) {
    status = rejectedStatus;
    body = rejectedBody;

    assertThatThrownBy(() -> source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  static Stream<Arguments> rejections() {
    return Stream.of(
        Arguments.of(401, NOT_FOUND_BODY),
        Arguments.of(403, NOT_FOUND_BODY),
        Arguments.of(429, NOT_FOUND_BODY),
        Arguments.of(500, NOT_FOUND_BODY),
        Arguments.of(503, NOT_FOUND_BODY),
        Arguments.of(404, "<html>Not Found</html>"));
  }

  @Test
  void maps_connection_failures_to_unavailable() {
    server.stop(0);
    stopped = true;

    assertThatThrownBy(() -> source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  @Test
  void maps_malformed_bodies_to_unavailable() {
    body = "{";

    assertThatThrownBy(() -> source.fetchDaily("AAPL", TestMarketData.FROM, TestMarketData.TO))
        .isInstanceOf(MarketDataUnavailableException.class);
  }

  private static Map<String, String> queryOf(RecordedRequest request) {
    return Arrays.stream(request.rawQuery().split("&"))
        .map(pair -> pair.split("=", 2))
        .collect(Collectors.toMap(pair -> pair[0], pair -> pair[1]));
  }

  private static String fixture(String name) {
    try (InputStream input =
        YahooFinanceMarketDataSourceTest.class.getResourceAsStream("/yahoo/" + name)) {
      return new String(input.readAllBytes(), UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
