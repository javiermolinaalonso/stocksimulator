package com.simulator.config;

import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.engine.BrownianBridgeIntradayGenerator;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.service.IdGenerator;
import com.simulator.service.properties.SimulationProperties;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(SimulationProperties.class)
public class SimulationWiring {

  @Bean
  PriceModels priceModels() {
    return PriceModels.standard();
  }

  @Bean
  AssetProfiles assetProfiles() {
    return AssetProfiles.standard();
  }

  @Bean
  TradingCalendar tradingCalendar() {
    return TradingCalendar.weekdays();
  }

  @Bean
  SimulationEngine simulationEngine(PriceModels priceModels, TradingCalendar calendar) {
    return new SimulationEngine(
        calendar, new BrownianBridgeIntradayGenerator(), SeededRandomProvider::new, priceModels);
  }

  @Bean
  IdGenerator idGenerator() {
    return UUID::randomUUID;
  }
}
