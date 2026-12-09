package com.simulator.persistence.yahoo;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.port.MarketDataSource;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;

public final class YahooFinanceMarketDataSource implements MarketDataSource {

  // Yahoo rechaza los clientes sin un User-Agent de navegador.
  private static final String USER_AGENT =
      "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko)"
          + " Chrome/124.0.0.0 Safari/537.36";
  private static final int OK = 200;
  private static final int NOT_FOUND = 404;

  private final String baseUrl;
  private final Duration timeout;
  private final HttpClient client;
  private final YahooChartParser parser = new YahooChartParser();

  public YahooFinanceMarketDataSource(URI baseUri, Duration timeout) {
    String base = baseUri.toString();
    this.baseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    this.timeout = timeout;
    this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
  }

  @Override
  public MarketHistory fetchDaily(String symbol, LocalDate from, LocalDate to) {
    HttpResponse<String> response = send(requestFor(symbol, from, to));
    int status = response.statusCode();
    if (status == OK) {
      return parser.parse(symbol, response.body());
    }
    if (status == NOT_FOUND) {
      // Solo la API de gráficos responde un 404 con el error "Not Found" en JSON; cualquier otro
      // cuerpo acaba en "no disponible".
      parser.parse(symbol, response.body());
    }
    throw new MarketDataUnavailableException("Yahoo Finance answered HTTP " + status, null);
  }

  // period1 y period2 dejan margen de días para cubrir husos de UTC-10 a UTC+13; el recorte exacto
  // lo hace AdjustedCandles con la fecha local del mercado.
  private HttpRequest requestFor(String symbol, LocalDate from, LocalDate to) {
    long period1 = from.minusDays(1).atStartOfDay(ZoneOffset.UTC).toEpochSecond();
    long period2 = to.plusDays(2).atStartOfDay(ZoneOffset.UTC).toEpochSecond();
    String encoded = URLEncoder.encode(symbol, UTF_8).replace("+", "%20");
    URI uri =
        URI.create(
            baseUrl
                + "/v8/finance/chart/"
                + encoded
                + "?period1="
                + period1
                + "&period2="
                + period2
                + "&interval=1d");
    return HttpRequest.newBuilder(uri)
        .timeout(timeout)
        .header("User-Agent", USER_AGENT)
        .GET()
        .build();
  }

  private HttpResponse<String> send(HttpRequest request) {
    try {
      return client.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
    } catch (IOException e) {
      throw new MarketDataUnavailableException("Could not reach Yahoo Finance", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new MarketDataUnavailableException("Interrupted while calling Yahoo Finance", e);
    }
  }
}
