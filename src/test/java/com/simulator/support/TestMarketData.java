package com.simulator.support;

import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.model.Candle;
import java.time.LocalDate;
import java.util.List;

public final class TestMarketData {

  public static final LocalDate FROM = LocalDate.of(2025, 1, 2);
  public static final LocalDate TO = LocalDate.of(2025, 1, 8);

  // Mismas cifras que la respuesta grabada chart-aapl.json: split 2:1 entre el 3 y el 7 de enero
  // (factor 0,5 antes, 1 después) y una sesión vacía el 6.
  public static final List<MarketSession> AAPL_SESSIONS =
      List.of(
          session(LocalDate.of(2025, 1, 2), 200.0, 220.0, 190.0, 210.0, 105.0, 1000L),
          session(LocalDate.of(2025, 1, 3), 210.0, 216.0, 200.0, 204.0, 102.0, 2000L),
          session(LocalDate.of(2025, 1, 6), null, null, null, null, null, null),
          session(LocalDate.of(2025, 1, 7), 102.0, 104.0, 101.0, 106.0, 106.0, 1500L),
          session(LocalDate.of(2025, 1, 8), 106.0, 112.0, 104.0, 110.0, 110.0, 0L));

  // Factores 0,5 y 1 exactos en binario: se compara con igualdad estricta.
  public static final List<Candle> AAPL_CANDLES =
      List.of(
          new Candle(LocalDate.of(2025, 1, 2), 100.0, 110.0, 95.0, 105.0, 1000L),
          new Candle(LocalDate.of(2025, 1, 3), 105.0, 108.0, 100.0, 102.0, 2000L),
          new Candle(LocalDate.of(2025, 1, 7), 102.0, 106.0, 101.0, 106.0, 1500L),
          new Candle(LocalDate.of(2025, 1, 8), 106.0, 112.0, 104.0, 110.0, 0L));

  private TestMarketData() {}

  public static MarketHistory history(String symbol) {
    return new MarketHistory(symbol, "Apple Inc.", "USD", AAPL_SESSIONS);
  }

  public static MarketSession session(
      LocalDate date,
      Double open,
      Double high,
      Double low,
      Double close,
      Double adjustedClose,
      Long volume) {
    return new MarketSession(date, open, high, low, close, adjustedClose, volume);
  }
}
