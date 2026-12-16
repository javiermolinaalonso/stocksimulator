package com.simulator.config;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.option.OptionActivityParameters;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.domain.option.OptionSpreadParameters;
import com.simulator.service.OptionChainService;
import com.simulator.service.RateCurveService;
import com.simulator.service.ScheduledEventService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.OptionSurfaceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({OptionChainProperties.class, OptionSurfaceProperties.class})
public class OptionWiring {

  @Bean
  ImpliedVolatilitySurfaces impliedVolatilitySurfaces(OptionSurfaceProperties properties) {
    return new ImpliedVolatilitySurfaces(properties.profile());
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
      OptionChains chains,
      RateCurveService rates,
      ScheduledEventService events) {
    return new OptionChainService(simulations, chains, rates, events);
  }
}
