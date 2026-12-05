package com.simulator.config;

import com.simulator.domain.indicator.MovingAverageCalculator;
import com.simulator.domain.strategy.TradingStrategy;
import com.simulator.domain.strategy.movingaverage.MovingAverageCrossoverStrategy;
import com.simulator.service.BacktestService;
import com.simulator.service.SimulationService;
import com.simulator.service.StrategyCatalog;
import com.simulator.service.indicators.Ta4jMovingAverageCalculator;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StrategyWiring {

  @Bean
  MovingAverageCalculator movingAverageCalculator() {
    return new Ta4jMovingAverageCalculator();
  }

  @Bean
  MovingAverageCrossoverStrategy movingAverageCrossoverStrategy(
      MovingAverageCalculator calculator) {
    return new MovingAverageCrossoverStrategy(calculator);
  }

  @Bean
  StrategyCatalog strategyCatalog(List<TradingStrategy> strategies) {
    return new StrategyCatalog(strategies);
  }

  @Bean
  BacktestService backtestService(SimulationService simulations, StrategyCatalog catalog) {
    return new BacktestService(simulations, catalog);
  }
}
