package com.simulator.config;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.service.ForecastService;
import com.simulator.service.SimulationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ForecastWiring {

  @Bean
  Forecaster forecaster(TradingCalendar calendar) {
    return new Forecaster(calendar, SeededRandomProvider::new, new GjrGarchEstimator());
  }

  @Bean
  ForecastService forecastService(SimulationService simulations, Forecaster forecaster) {
    return new ForecastService(simulations, forecaster);
  }
}
