package com.simulator.persistence.twelvedata;

import com.simulator.domain.market.MarketDataRateLimitedException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.market.TickerNotInPlanException;
import com.simulator.domain.market.UnknownTickerException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Ningún mensaje copia el cuerpo ni las causas: la fuente puede repetir la query, y con ella la
// clave.
final class TwelveDataResponseParser {

  record TimeSeriesPage(String currency, List<MarketSession> sessions) {}

  private static final int BAD_REQUEST = 400;
  private static final int NOT_FOUND = 404;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int OK = 200;
  private static final String NO_DATA_MESSAGE = "No data is available";
  private static final String PLAN_MESSAGE = "available starting with";

  private final JsonMapper mapper = JsonMapper.builder().build();

  TimeSeriesPage parse(String symbol, int httpStatus, String body) {
    JsonNode root = read(body);
    if (root != null && isError(root)) {
      return fromError(symbol, root);
    }
    if (httpStatus != OK) {
      throw fromHttpStatus(symbol, httpStatus);
    }
    if (root == null) {
      throw unavailable("Twelve Data response is not valid JSON");
    }
    JsonNode values = root.path("values");
    if (!values.isArray()) {
      throw unavailable("Twelve Data response has no values");
    }
    List<MarketSession> sessions = new ArrayList<>(values.size());
    for (JsonNode value : values) {
      sessions.add(toSession(value));
    }
    JsonNode currency = root.path("meta").path("currency");
    return new TimeSeriesPage(currency.isString() ? currency.asString() : null, sessions);
  }

  private JsonNode read(String body) {
    try {
      return mapper.readTree(body);
    } catch (JacksonException e) {
      return null;
    }
  }

  // Sin cuerpo de error propio (vacío, HTML de un proxy...) manda el estado HTTP.
  private static RuntimeException fromHttpStatus(String symbol, int httpStatus) {
    return switch (httpStatus) {
      case TOO_MANY_REQUESTS ->
          new MarketDataRateLimitedException("Twelve Data rate limit reached");
      case NOT_FOUND -> new UnknownTickerException(symbol);
      default -> unavailable("Twelve Data answered HTTP " + httpStatus);
    };
  }

  private static boolean isError(JsonNode root) {
    return "error".equals(root.path("status").asString(""));
  }

  private static TimeSeriesPage fromError(String symbol, JsonNode root) {
    int code = root.path("code").asInt(0);
    String message = root.path("message").asString("");
    return switch (code) {
      case BAD_REQUEST -> {
        if (message.contains(NO_DATA_MESSAGE)) {
          yield new TimeSeriesPage(null, List.of());
        }
        throw unavailable("Twelve Data rejected the request");
      }
      case NOT_FOUND ->
          throw message.toLowerCase(Locale.ROOT).contains(PLAN_MESSAGE)
              ? new TickerNotInPlanException(symbol)
              : new UnknownTickerException(symbol);
      case TOO_MANY_REQUESTS ->
          throw new MarketDataRateLimitedException("Twelve Data rate limit reached");
      default -> throw unavailable("Twelve Data answered error code " + code);
    };
  }

  private static MarketSession toSession(JsonNode value) {
    JsonNode datetime = value.path("datetime");
    if (!datetime.isString()) {
      throw unavailable("Twelve Data response has a session without datetime");
    }
    LocalDate date;
    try {
      date = LocalDate.parse(datetime.asString());
    } catch (DateTimeException e) {
      throw unavailable("Twelve Data response has an invalid datetime");
    }
    Double close = decimal(value.path("close"));
    return new MarketSession(
        date,
        decimal(value.path("open")),
        decimal(value.path("high")),
        decimal(value.path("low")),
        close,
        close,
        integer(value.path("volume")));
  }

  private static Double decimal(JsonNode node) {
    if (node.isNumber()) {
      return node.asDouble();
    }
    if (node.isString()) {
      try {
        return Double.valueOf(node.asString().strip());
      } catch (NumberFormatException e) {
        return null;
      }
    }
    return null;
  }

  private static Long integer(JsonNode node) {
    if (node.isIntegralNumber()) {
      return node.asLong();
    }
    if (node.isString()) {
      try {
        return Long.valueOf(node.asString().strip());
      } catch (NumberFormatException e) {
        return null;
      }
    }
    return null;
  }

  private static MarketDataUnavailableException unavailable(String reason) {
    return new MarketDataUnavailableException(reason, null);
  }
}
