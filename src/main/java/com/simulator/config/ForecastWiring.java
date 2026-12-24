package com.simulator.config;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.estimation.GjrGarchEstimator;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.domain.forecast.walkforward.WalkForward;
import com.simulator.service.ForecastService;
import com.simulator.service.RangeValidationService;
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

  @Bean
  WalkForward walkForward(Forecaster forecaster) {
    return new WalkForward(forecaster);
  }

  @Bean
  RangeValidationService rangeValidationService(
      SimulationService simulations, WalkForward walkForward) {
    return new RangeValidationService(simulations, walkForward);
  }
}
