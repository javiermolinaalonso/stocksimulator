package com.simulator.config;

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
import com.simulator.service.OptionChainService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.OptionChainProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(OptionChainProperties.class)
public class OptionWiring {

  @Bean
  VolatilitySurfaceProfiles volatilitySurfaceProfiles() {
    return VolatilitySurfaceProfiles.standard();
  }

  @Bean
  ImpliedVolatilitySurfaces impliedVolatilitySurfaces(
      PriceModels priceModels, VolatilitySurfaceProfiles profiles) {
    return new ImpliedVolatilitySurfaces(priceModels, profiles);
  }

  @Bean
  OptionExpiryCalendar optionExpiryCalendar(TradingCalendar calendar) {
    return new OptionExpiryCalendar(calendar);
  }

  @Bean
  OptionChains optionChains(
      OptionExpiryCalendar expiryCalendar, ImpliedVolatilitySurfaces surfaces) {
    return new OptionChains(
        expiryCalendar,
        surfaces,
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
}
