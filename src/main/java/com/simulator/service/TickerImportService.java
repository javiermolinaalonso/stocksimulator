package com.simulator.service;

import com.simulator.domain.market.AdjustedCandles;
import com.simulator.domain.market.MarketHistory;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.MarketDataSource;
import com.simulator.service.exceptions.InvalidTickerImportException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class TickerImportService {

  private static final Pattern TICKER = Pattern.compile("[A-Z0-9.^=-]{1,20}");
  private static final int MAX_YEARS = 20;

  private final MarketDataSource source;
  private final SimulationService simulations;
  private final IdGenerator ids;
  private final Clock clock;

  public TickerImportService(
      MarketDataSource source, SimulationService simulations, IdGenerator ids, Clock clock) {
    this.source = source;
    this.simulations = simulations;
    this.ids = ids;
    this.clock = clock;
  }

  public SimulationResult importTicker(String ticker, LocalDate from, LocalDate to) {
    String symbol = normalize(ticker);
    requireValidPeriod(from, to);
    MarketHistory history = source.fetchDaily(symbol, from, to);
    List<Candle> candles = AdjustedCandles.of(history.sessions(), from, to);
    if (candles.isEmpty()) {
      throw new InvalidTickerImportException("from", "No hay sesiones con datos en ese periodo.");
    }
    return simulations.storeImported(toResult(symbol, history, candles));
  }

  private static String normalize(String ticker) {
    String symbol = ticker.strip().toUpperCase(Locale.ROOT);
    if (!TICKER.matcher(symbol).matches()) {
      throw new InvalidTickerImportException(
          "ticker",
          "El ticker debe tener entre 1 y 20 caracteres: letras, números, punto, guion, ^ o =.");
    }
    return symbol;
  }

  private void requireValidPeriod(LocalDate from, LocalDate to) {
    if (!from.isBefore(to)) {
      throw new InvalidTickerImportException(
          "to", "La fecha «hasta» debe ser posterior a «desde».");
    }
    if (to.isAfter(LocalDate.ofInstant(clock.instant(), clock.getZone()))) {
      throw new InvalidTickerImportException(
          "to", "La fecha «hasta» no puede ser posterior a hoy.");
    }
    if (from.isBefore(to.minusYears(MAX_YEARS))) {
      throw new InvalidTickerImportException(
          "from", "El periodo no puede superar %d años.".formatted(MAX_YEARS));
    }
  }

  // Una serie real no tiene semilla, deriva ni volatilidad de generación: van a 0 porque no
  // aplican, y la primera sesión hace de fecha y precio iniciales.
  private SimulationResult toResult(String symbol, MarketHistory history, List<Candle> candles) {
    Candle firstSession = candles.getFirst();
    SimulationConfig config =
        new SimulationConfig(
            symbol, firstSession.date(), candles.size(), 1, 0L, firstSession.open(), 0.0, 0.0);
    AssetOrigin origin = new AssetOrigin.Imported(symbol, history.name(), history.currency());
    return new SimulationResult(
        ids.generate(), config, List.of(new SimulatedPath(0, candles)), origin);
  }
}
