package com.simulator.config;

import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.engine.BrownianBridgeIntradayGenerator;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.SimulationEngine;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.option.OptionActivityParameters;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.domain.option.OptionSpreadParameters;
import com.simulator.domain.option.VolatilitySurfaceProfiles;
import com.simulator.service.IdGenerator;
import com.simulator.service.OptionChainService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.SimulationProperties;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({SimulationProperties.class, OptionChainProperties.class})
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
  OptionChains optionChains(PriceModels priceModels, TradingCalendar calendar) {
    return new OptionChains(
        new OptionExpiryCalendar(calendar),
        new ImpliedVolatilitySurfaces(priceModels, VolatilitySurfaceProfiles.standard()),
        OptionSpreadParameters.standard(),
        OptionActivityParameters.standard(),
        SeededRandomProvider::new);
  }

  @Bean
  OptionChainService optionChainService(
      SimulationService simulations,
      SimulationEngine engine,
      OptionChains chains,
      OptionChainProperties properties) {
    return new OptionChainService(simulations, engine, chains, properties);
  }

  @Bean
  IdGenerator idGenerator() {
    return UUID::randomUUID;
  }
}
