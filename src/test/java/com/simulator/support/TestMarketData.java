package com.simulator.support;

import com.simulator.domain.market.ImportedSeries;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.market.MarketSession;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.service.IdGenerator;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public final class TestMarketData {

  public static final LocalDate FROM = LocalDate.of(2025, 1, 2);
  public static final LocalDate TO = LocalDate.of(2025, 1, 8);

  // Hoy = 2026-12-07 en UTC: los casos de "hasta > hoy" y de 20 años se calculan desde aquí.
  public static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);

  public static final String NAME = "Apple Inc.";
  public static final String CURRENCY = "USD";

  public static final MarketSession EMPTY_SESSION =
      session(LocalDate.of(2025, 1, 6), null, null, null, null, null, null);

  // Sesiones sin ajustar de una fuente con cierre ajustado aparte: split 2:1 entre el 3 y el 7 de
  // enero (factor 0,5 antes, 1 después) y una sesión vacía el 6.
  public static final List<MarketSession> AAPL_SESSIONS =
      List.of(
          session(LocalDate.of(2025, 1, 2), 200.0, 220.0, 190.0, 210.0, 105.0, 1000L),
          session(LocalDate.of(2025, 1, 3), 210.0, 216.0, 200.0, 204.0, 102.0, 2000L),
          EMPTY_SESSION,
          session(LocalDate.of(2025, 1, 7), 102.0, 104.0, 101.0, 106.0, 106.0, 1500L),
          session(LocalDate.of(2025, 1, 8), 106.0, 112.0, 104.0, 110.0, 110.0, 0L));

  // Factores 0,5 y 1 exactos en binario: se compara con igualdad estricta.
  public static final List<Candle> AAPL_CANDLES =
      List.of(
          new Candle(LocalDate.of(2025, 1, 2), 100.0, 110.0, 95.0, 105.0, 1000L),
          new Candle(LocalDate.of(2025, 1, 3), 105.0, 108.0, 100.0, 102.0, 2000L),
          new Candle(LocalDate.of(2025, 1, 7), 102.0, 106.0, 101.0, 106.0, 1500L),
          new Candle(LocalDate.of(2025, 1, 8), 106.0, 112.0, 104.0, 110.0, 0L));

  // Mismas cifras que la respuesta grabada twelvedata/time-series-aapl.json: con adjust=all los
  // OHLC ya llegan ajustados y el adaptador entrega adjustedClose = close (factor 1 exacto).
  public static final List<MarketSession> AAPL_ADJUSTED_SESSIONS =
      AAPL_CANDLES.stream()
          .map(candle ->
              session(
                  candle.date(),
                  candle.open(),
                  candle.high(),
                  candle.low(),
                  candle.close(),
                  candle.close(),
                  candle.volume()))
          .toList();

  // Métricas de AAPL_CANDLES calculadas en #62: (110/105)^(252/3) − 1 y la desviación muestral
  // de los tres log-rendimientos × √252.
  public static final double AAPL_ANNUALIZED_RETURN = 48.783385971121234;
  public static final double AAPL_ANNUALIZED_VOLATILITY = 0.6117988008864013;

  // El exponente 84 amplifica el error relativo de pow; 1e-9 sobre ~48,8 sigue siendo ~2e-11
  // relativo. La volatilidad no pasa por pow y admite 1e-12.
  public static final double RETURN_TOLERANCE = 1e-9;
  public static final double VOLATILITY_TOLERANCE = 1e-12;

  private TestMarketData() {}

  public static MarketHistory history(String symbol) {
    return new MarketHistory(symbol, NAME, CURRENCY, AAPL_SESSIONS);
  }

  public static MarketHistory emptyHistory(String symbol) {
    return new MarketHistory(symbol, NAME, CURRENCY, List.of(EMPTY_SESSION));
  }

  // UUIDs …01, …02, …03 en orden de petición; se comparte entre servicios para que nunca choquen.
  public static IdGenerator sequentialIds() {
    AtomicLong next = new AtomicLong();
    return () -> new UUID(0L, next.incrementAndGet());
  }

  public static UUID id(long sequence) {
    return new UUID(0L, sequence);
  }

  public static SimulationResult imported(UUID id, String symbol) {
    return imported(id, symbol, AAPL_CANDLES);
  }

  public static SimulationResult imported(UUID id, String symbol, List<Candle> candles) {
    return ImportedSeries.toResult(
        id, symbol, new AssetOrigin.Imported(symbol, NAME, CURRENCY), candles);
  }

  // Respuesta grabada de Twelve Data en src/test/resources/twelvedata/.
  public static String recordedResponse(String name) {
    try (InputStream input = TestMarketData.class.getResourceAsStream("/twelvedata/" + name)) {
      if (input == null) {
        throw new IllegalArgumentException("missing recorded response: " + name);
      }
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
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
