package com.simulator.persistence.yahoo;

import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.market.UnknownTickerException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class YahooChartParser {

  private static final String NOT_FOUND_CODE = "Not Found";

  private final JsonMapper mapper = JsonMapper.builder().build();

  MarketHistory parse(String requestedSymbol, String body) {
    JsonNode chart = readChart(body);
    JsonNode result = chart.path("result");
    if (result.isArray() && !result.isEmpty()) {
      return toHistory(requestedSymbol, result.get(0));
    }
    String errorCode = chart.path("error").path("code").asString("");
    if (NOT_FOUND_CODE.equals(errorCode)) {
      throw new UnknownTickerException(requestedSymbol);
    }
    throw unavailable("Yahoo returned no result (error: " + errorCode + ")", null);
  }

  private JsonNode readChart(String body) {
    JsonNode chart;
    try {
      chart = mapper.readTree(body).path("chart");
    } catch (JacksonException e) {
      throw unavailable("Yahoo response is not valid JSON", e);
    }
    if (!chart.isObject()) {
      throw unavailable("Yahoo response has no chart", null);
    }
    return chart;
  }

  private static MarketHistory toHistory(String requestedSymbol, JsonNode result) {
    JsonNode meta = result.path("meta");
    ZoneId zone = zoneOf(meta);
    JsonNode quote = result.path("indicators").path("quote").path(0);
    JsonNode adjusted = result.path("indicators").path("adjclose").path(0).path("adjclose");
    JsonNode timestamps = result.path("timestamp");

    List<MarketSession> sessions = new ArrayList<>();
    for (int i = 0; i < timestamps.size(); i++) {
      JsonNode timestamp = timestamps.get(i);
      if (!timestamp.isNumber()) {
        throw unavailable("Yahoo response has a session without timestamp", null);
      }
      LocalDate date = Instant.ofEpochSecond(timestamp.asLong()).atZone(zone).toLocalDate();
      sessions.add(
          new MarketSession(
              date,
              decimal(quote.path("open"), i),
              decimal(quote.path("high"), i),
              decimal(quote.path("low"), i),
              decimal(quote.path("close"), i),
              decimal(adjusted, i),
              integer(quote.path("volume"), i)));
    }
    String currency = meta.path("currency").asString(null);
    return new MarketHistory(requestedSymbol, nameOf(meta, requestedSymbol), currency, sessions);
  }

  private static ZoneId zoneOf(JsonNode meta) {
    String name = meta.path("exchangeTimezoneName").asString("");
    try {
      return ZoneId.of(name);
    } catch (DateTimeException e) {
      throw unavailable("Yahoo response has an invalid exchange time zone: " + name, e);
    }
  }

  private static String nameOf(JsonNode meta, String fallback) {
    String longName = meta.path("longName").asString("");
    if (!longName.isBlank()) {
      return longName;
    }
    String shortName = meta.path("shortName").asString("");
    return shortName.isBlank() ? fallback : shortName;
  }

  private static Double decimal(JsonNode values, int index) {
    JsonNode value = values.path(index);
    return value.isNumber() ? value.asDouble() : null;
  }

  private static Long integer(JsonNode values, int index) {
    JsonNode value = values.path(index);
    return value.isNumber() ? value.asLong() : null;
  }

  private static MarketDataUnavailableException unavailable(String reason, Throwable cause) {
    return new MarketDataUnavailableException(reason, cause);
  }
}
