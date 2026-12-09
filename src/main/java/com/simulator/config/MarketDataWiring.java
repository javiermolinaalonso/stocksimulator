package com.simulator.config;

import com.simulator.domain.port.MarketDataSource;
import com.simulator.persistence.yahoo.YahooFinanceMarketDataSource;
import com.simulator.service.IdGenerator;
import com.simulator.service.SimulationService;
import com.simulator.service.TickerImportService;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MarketDataWiring {

  private static final URI YAHOO_BASE_URI = URI.create("https://query1.finance.yahoo.com");
  private static final Duration YAHOO_TIMEOUT = Duration.ofSeconds(10);

  @Bean
  Clock clock() {
    return Clock.systemDefaultZone();
  }

  @Bean
  MarketDataSource marketDataSource() {
    return new YahooFinanceMarketDataSource(YAHOO_BASE_URI, YAHOO_TIMEOUT);
  }

  @Bean
  TickerImportService tickerImportService(
      MarketDataSource source, SimulationService simulations, IdGenerator ids, Clock clock) {
    return new TickerImportService(source, simulations, ids, clock);
  }
}
