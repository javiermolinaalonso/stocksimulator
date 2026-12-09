package com.simulator.support;

import com.simulator.domain.market.MarketDataNotConfiguredException;
import com.simulator.domain.market.MarketDataRateLimitedException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.TickerNotInPlanException;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.domain.port.MarketDataSource;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * Fuente de mercado sin red: "ZZZZ" no existe, "DOWN" no responde, "EMPTY" no tiene sesiones con
 * datos, "NOKEY" no tiene clave configurada, "BUSY" agota la cuota, "NOPLAN" queda fuera del plan y
 * cualquier otro símbolo devuelve el histórico de AAPL.
 */
public final class FakeMarketDataSource implements MarketDataSource {

  public static final String UNKNOWN = "ZZZZ";
  public static final String UNAVAILABLE = "DOWN";
  public static final String EMPTY = "EMPTY";
  public static final String NOT_CONFIGURED = "NOKEY";
  public static final String RATE_LIMITED = "BUSY";
  public static final String NOT_IN_PLAN = "NOPLAN";

  public record Request(String symbol, LocalDate from, LocalDate to) {}

  private final Map<String, Integer> calls = new HashMap<>();
  private Request lastRequest;

  @Override
  public MarketHistory fetchDaily(String symbol, LocalDate from, LocalDate to) {
    calls.merge(symbol, 1, Integer::sum);
    lastRequest = new Request(symbol, from, to);
    return switch (symbol) {
      case UNKNOWN -> throw new UnknownTickerException(symbol);
      case UNAVAILABLE -> throw new MarketDataUnavailableException("down", null);
      case EMPTY -> TestMarketData.emptyHistory(symbol);
      case NOT_CONFIGURED -> throw new MarketDataNotConfiguredException("missing api key");
      case RATE_LIMITED -> throw new MarketDataRateLimitedException("code 429");
      case NOT_IN_PLAN -> throw new TickerNotInPlanException(symbol);
      default -> TestMarketData.history(symbol);
    };
  }

  public int calls(String symbol) {
    return calls.getOrDefault(symbol, 0);
  }

  public int totalCalls() {
    return calls.values().stream().mapToInt(Integer::intValue).sum();
  }

  public Request lastRequest() {
    return lastRequest;
  }
}
