package com.simulator.config;

import com.simulator.domain.port.MarketDataSource;
import com.simulator.persistence.twelvedata.TwelveDataMarketDataSource;
import com.simulator.service.IdGenerator;
import com.simulator.service.SimulationService;
import com.simulator.service.TickerImportService;
import com.simulator.service.properties.TwelveDataProperties;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(TwelveDataProperties.class)
public class MarketDataWiring {

  @Bean
  Clock clock() {
    return Clock.systemDefaultZone();
  }

  @Bean
  MarketDataSource marketDataSource(TwelveDataProperties properties) {
    return new TwelveDataMarketDataSource(
        properties.baseUrl(), properties.apiKey(), properties.timeout());
  }

  @Bean
  TickerImportService tickerImportService(
      MarketDataSource source, SimulationService simulations, IdGenerator ids, Clock clock) {
    return new TickerImportService(source, simulations, ids, clock);
  }
}
