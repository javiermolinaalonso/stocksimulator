package com.simulator.domain.port;

import com.simulator.domain.market.MarketHistory;
import java.time.LocalDate;

public interface MarketDataSource {

  // Puede devolver sesiones fuera de [from, to] o incompletas: las filtra AdjustedCandles, no el
  // adaptador. Lanza UnknownTickerException si la fuente no conoce el símbolo y
  // MarketDataUnavailableException si no responde, rechaza la petición o la respuesta no se
  // entiende.
  MarketHistory fetchDaily(String symbol, LocalDate from, LocalDate to);
}
