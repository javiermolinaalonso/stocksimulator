package com.simulator.persistence.twelvedata;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.simulator.domain.market.MarketDataNotConfiguredException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.port.MarketDataSource;
import com.simulator.persistence.twelvedata.TwelveDataResponseParser.TimeSeriesPage;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// Sin reintentos ni caché (ADR 0006). La clave solo viaja en la query de la petición: ningún
// mensaje ni causa de las excepciones propias la incluye, ni copia la URI o el cuerpo recibido.
public final class TwelveDataMarketDataSource implements MarketDataSource {

  private static final int WINDOW_DAYS = 5000;

  private final String baseUrl;
  private final String apiKey;
  private final Duration timeout;
  private final HttpClient client;
  private final TwelveDataResponseParser parser = new TwelveDataResponseParser();

  public TwelveDataMarketDataSource(URI baseUri, String apiKey, Duration timeout) {
    String base = baseUri.toString();
    this.baseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    this.apiKey = apiKey == null ? "" : apiKey.strip();
    this.timeout = timeout;
    this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
  }

  @Override
  public MarketHistory fetchDaily(String symbol, LocalDate from, LocalDate to) {
    if (apiKey.isEmpty()) {
      throw new MarketDataNotConfiguredException("Twelve Data API key is not configured");
    }
    // end_date deja un día de margen para cubrir el último día pedido.
    LocalDate end = to.plusDays(1);
    List<MarketSession> sessions = new ArrayList<>();
    String currency = null;
    LocalDate lastDate = null;
    for (LocalDate start = from; start.isBefore(end); ) {
      LocalDate windowEnd = start.plusDays(WINDOW_DAYS);
      if (windowEnd.isAfter(end)) {
        windowEnd = end;
      }
      TimeSeriesPage page = fetchWindow(symbol, start, windowEnd);
      if (currency == null) {
        currency = page.currency();
      }
      for (MarketSession session : page.sessions()) {
        // end_date puede ser inclusivo: el día de empalme llegaría en dos ventanas.
        if (lastDate == null || session.date().isAfter(lastDate)) {
          sessions.add(session);
          lastDate = session.date();
        }
      }
      start = windowEnd;
    }
    return new MarketHistory(symbol, symbol, currency, sessions);
  }

  private TimeSeriesPage fetchWindow(String symbol, LocalDate start, LocalDate end) {
    HttpResponse<String> response = send(requestFor(symbol, start, end));
    return parser.parse(symbol, response.statusCode(), response.body());
  }

  private HttpRequest requestFor(String symbol, LocalDate start, LocalDate end) {
    URI uri =
        URI.create(
            baseUrl
                + "/time_series?symbol="
                + encode(symbol)
                + "&interval=1day&start_date="
                + start
                + "&end_date="
                + end
                + "&order=ASC&adjust=all&outputsize=5000&apikey="
                + encode(apiKey));
    return HttpRequest.newBuilder(uri).timeout(timeout).GET().build();
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, UTF_8).replace("+", "%20");
  }

  private HttpResponse<String> send(HttpRequest request) {
    try {
      return client.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
    } catch (IOException e) {
      throw new MarketDataUnavailableException("Could not reach Twelve Data", null);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new MarketDataUnavailableException("Interrupted while calling Twelve Data", null);
    }
  }
}
