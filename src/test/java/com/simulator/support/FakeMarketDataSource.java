package com.simulator.support;

import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.domain.port.MarketDataSource;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * Fuente de mercado sin red: "ZZZZ" no existe, "DOWN" no responde, "EMPTY" no tiene sesiones con
 * datos y cualquier otro símbolo devuelve el histórico de AAPL.
 */
public final class FakeMarketDataSource implements MarketDataSource {

  public static final String UNKNOWN = "ZZZZ";
  public static final String UNAVAILABLE = "DOWN";
  public static final String EMPTY = "EMPTY";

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
